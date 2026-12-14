package com.dungeonMaster.geography

import java.util.PriorityQueue

internal enum class EffectiveHydrologyFlowPolicy { CONSERVATIVE, LEGACY }

internal data class EffectiveHydrologyFlowResult(
    val nodes: List<EffectiveHydrologyNode>,
    val edges: List<EffectiveFlowEdge>
)

/** Deterministic node traversal and flow propagation shared by the two graph input policies. */
internal object EffectiveHydrologyFlowPropagation {
    fun propagate(
        nodes: List<EffectiveHydrologyNode>,
        edges: List<EffectiveFlowEdge>,
        sources: List<HydrologicalSource>,
        losses: List<HydrologicalLoss>,
        policy: EffectiveHydrologyFlowPolicy,
        cycleMessage: String,
        conservativeOverflowByNode: Map<String, Double> = emptyMap()
    ): EffectiveHydrologyFlowResult {
        val uniqueNodes = nodes.distinctBy { it.id }
        val nodeById = uniqueNodes.associateBy { it.id }
        val incomingEdges = edges.groupBy { it.to }
        val outgoingEdges = edges.groupBy { it.from }
        val order = topologicalOrder(uniqueNodes, incomingEdges, outgoingEdges, policy, cycleMessage)
        val volumes = propagateVolumes(uniqueNodes, order, outgoingEdges, sources, losses, policy, conservativeOverflowByNode)
        val unresolvedMessage = if (policy == EffectiveHydrologyFlowPolicy.CONSERVATIVE) {
            "Unresolved conservative effective edges"
        } else {
            "Effective graph has unresolved edge volumes"
        }
        require(volumes.size == edges.size) { unresolvedMessage }
        val flowedEdges = edges.map { edge -> edge.copy(annualVolumeM3 = volumes.getValue(edge.id)) }
        return EffectiveHydrologyFlowResult(uniqueNodes, flowedEdges)
    }

    private fun topologicalOrder(
        nodes: List<EffectiveHydrologyNode>,
        incomingEdges: Map<String, List<EffectiveFlowEdge>>,
        outgoingEdges: Map<String, List<EffectiveFlowEdge>>,
        policy: EffectiveHydrologyFlowPolicy,
        cycleMessage: String
    ): List<String> {
        val indegree = nodes.associate { it.id to incomingEdges[it.id].orEmpty().size }.toMutableMap()
        val ready = PriorityQueue<String>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        val order = mutableListOf<String>()
        while (ready.isNotEmpty()) {
            val id = ready.remove(); order += id
            outgoingEdges[id].orEmpty().forEach { edge ->
                if (policy == EffectiveHydrologyFlowPolicy.CONSERVATIVE) {
                    require(edge.to in indegree) { "Missing destination node ${edge.to}" }
                }
                indegree[edge.to] = indegree.getValue(edge.to) - 1
                if (indegree.getValue(edge.to) == 0) ready.add(edge.to)
            }
        }
        require(order.size == nodes.size) { cycleMessage }
        return order
    }

    private fun propagateVolumes(
        nodes: List<EffectiveHydrologyNode>,
        order: List<String>,
        outgoingEdges: Map<String, List<EffectiveFlowEdge>>,
        sources: List<HydrologicalSource>,
        losses: List<HydrologicalLoss>,
        policy: EffectiveHydrologyFlowPolicy,
        conservativeOverflowByNode: Map<String, Double>
    ): Map<String, Double> {
        val nodeById = nodes.associateBy { it.id }
        val inFlow = nodes.associate { it.id to 0.0 }.toMutableMap()
        val sourceTotals = sources.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val lossTotals = losses.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val volumes = mutableMapOf<String, Double>()
        for (id in order) {
            val node = nodeById.getValue(id)
            val available = inFlow.getValue(id) + (sourceTotals[id] ?: 0.0)
            val lossesAtNode = lossTotals[id] ?: 0.0
            val out = nodeOutflow(id, node.kind, available, lossesAtNode, policy, conservativeOverflowByNode)
            outgoingEdges[id].orEmpty().forEach { edge ->
                val amount = edgeFlow(edge.type, node.kind, out, available, lossesAtNode, policy)
                if (policy == EffectiveHydrologyFlowPolicy.CONSERVATIVE) {
                    require(amount.isFinite() && amount >= 0.0) { "Invalid computed flow on ${edge.id}" }
                }
                volumes[edge.id] = amount
                inFlow[edge.to] = inFlow.getValue(edge.to) + amount
            }
        }
        return volumes
    }

    private fun nodeOutflow(
        id: String,
        kind: String,
        available: Double,
        lossesAtNode: Double,
        policy: EffectiveHydrologyFlowPolicy,
        conservativeOverflowByNode: Map<String, Double>
    ): Double = when (policy) {
        EffectiveHydrologyFlowPolicy.CONSERVATIVE -> when {
            kind == "LAKE" -> conservativeOverflowByNode.getValue(id)
            kind.endsWith("OUTLET") -> 0.0
            else -> (available - lossesAtNode).coerceAtLeast(0.0)
        }
        EffectiveHydrologyFlowPolicy.LEGACY -> {
            val routed = if (kind == "LAKE") (available - lossesAtNode).coerceAtLeast(0.0)
            else available - lossesAtNode
            if (kind == "ENDORHEIC_LAKE" || kind.endsWith("OUTLET") || kind == "UNSUPPORTED_TERMINAL") 0.0 else routed
        }
    }

    private fun edgeFlow(
        edgeType: String,
        nodeKind: String,
        out: Double,
        available: Double,
        lossesAtNode: Double,
        policy: EffectiveHydrologyFlowPolicy
    ): Double = when (policy) {
        EffectiveHydrologyFlowPolicy.CONSERVATIVE ->
            if (edgeType == "LAKE_OVERFLOW") out else (available - lossesAtNode).coerceAtLeast(0.0)
        EffectiveHydrologyFlowPolicy.LEGACY -> if (edgeType == "LAKE_OVERFLOW" && nodeKind != "LAKE") 0.0 else out
    }
}
