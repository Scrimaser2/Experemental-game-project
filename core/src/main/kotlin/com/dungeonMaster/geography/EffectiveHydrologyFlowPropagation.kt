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
        val indegree = uniqueNodes.associate { it.id to incomingEdges[it.id].orEmpty().size }.toMutableMap()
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
        require(order.size == uniqueNodes.size) { cycleMessage }
        val inFlow = uniqueNodes.associate { it.id to 0.0 }.toMutableMap()
        val sourceTotals = sources.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val lossTotals = losses.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val volumes = mutableMapOf<String, Double>()
        for (id in order) {
            val node = nodeById.getValue(id)
            val available = inFlow.getValue(id) + (sourceTotals[id] ?: 0.0)
            val lossesAtNode = lossTotals[id] ?: 0.0
            val out = when (policy) {
                EffectiveHydrologyFlowPolicy.CONSERVATIVE ->
                    if (node.kind == "LAKE") conservativeOverflowByNode.getValue(id)
                    else if (node.kind.endsWith("OUTLET")) 0.0 else (available - lossesAtNode).coerceAtLeast(0.0)
                EffectiveHydrologyFlowPolicy.LEGACY -> {
                    val routed = if (node.kind == "LAKE") (available - lossesAtNode).coerceAtLeast(0.0)
                    else available - lossesAtNode
                    if (node.kind == "ENDORHEIC_LAKE" || node.kind.endsWith("OUTLET") || node.kind == "UNSUPPORTED_TERMINAL") 0.0
                    else routed
                }
            }
            outgoingEdges[id].orEmpty().forEach { edge ->
                val amount = when (policy) {
                    EffectiveHydrologyFlowPolicy.CONSERVATIVE ->
                        if (edge.type == "LAKE_OVERFLOW") out else (available - lossesAtNode).coerceAtLeast(0.0)
                    EffectiveHydrologyFlowPolicy.LEGACY ->
                        if (edge.type == "LAKE_OVERFLOW" && node.kind != "LAKE") 0.0 else out
                }
                if (policy == EffectiveHydrologyFlowPolicy.CONSERVATIVE) {
                    require(amount.isFinite() && amount >= 0.0) { "Invalid computed flow on ${edge.id}" }
                }
                volumes[edge.id] = amount
                inFlow[edge.to] = inFlow.getValue(edge.to) + amount
            }
        }
        val unresolvedMessage = if (policy == EffectiveHydrologyFlowPolicy.CONSERVATIVE) {
            "Unresolved conservative effective edges"
        } else {
            "Effective graph has unresolved edge volumes"
        }
        require(volumes.size == edges.size) { unresolvedMessage }
        val flowedEdges = edges.map { edge -> edge.copy(annualVolumeM3 = volumes.getValue(edge.id)) }
        return EffectiveHydrologyFlowResult(uniqueNodes, flowedEdges)
    }
}
