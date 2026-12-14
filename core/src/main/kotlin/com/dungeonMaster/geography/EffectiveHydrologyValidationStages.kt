package com.dungeonMaster.geography

import com.dungeonMaster.generation.GeneratedWorld

/** Independently checks graph paths against D8 geometry and published lake spillways. */
internal object EffectiveHydrologySpatialPathAuditor {
    fun audit(graph: EffectiveHydrologyGraphV1, world: GeneratedWorld): SpatialPathAudit =
        EffectiveHydrologySpatialAuditWorkspace(graph, world).audit()
}

/** Reconstructs independent spatial evidence while retaining edge and diagnostic order. */
private class EffectiveHydrologySpatialAuditWorkspace(
    private val graph: EffectiveHydrologyGraphV1,
    private val world: GeneratedWorld
) {
    private val size = world.size
    private val total = size * size
    private val receivers = graph.routingReceivers.takeIf { it.size == total } ?: world.hydrology.downstream.asList()
    private val lakeNodes = graph.lakeEquilibria.map { it.lakeNodeId }.toSet()
    private val issues = mutableListOf<String>()
    private val unsupported = mutableListOf<String>()
    private var uphillOriginal = 0
    private var uphillConditioned = 0
    private var maxOriginalRise = 0.0
    private var maxConditionedRise = 0.0
    private var conditionedToleranceViolations = 0

    fun audit(): SpatialPathAudit {
        graph.edges.forEach(::auditEdge)
        return SpatialPathAudit(issues.isEmpty(), issues.distinct(), unsupported.distinct(),
            uphillOriginal, uphillConditioned, maxOriginalRise, maxConditionedRise, conditionedToleranceViolations)
    }

    private fun auditEdge(edge: EffectiveFlowEdge) {
        if (edge.spatialStatus != "RECONSTRUCTED") {
            unsupported += edge.id
            issues += "UNSUPPORTED_SPATIAL_PATH:${edge.id}:${edge.spatialStatus}"
        }
        if (edge.parentRasterPath.isEmpty()) {
            auditMissingPath(edge)
            return
        }
        if (edge.type == "LAKE_OVERFLOW" && edge.parentRasterPath.size < 2) {
            unsupported += edge.id
            issues += "LAKE_OVERFLOW_SPILLWAY_PATH_INCOMPLETE:${edge.id}:${edge.parentRasterPath.size}"
        }
        auditSourceAndCells(edge)
        edge.parentRasterPath.zipWithNext().forEachIndexed { index, (from, to) -> auditTransition(edge, index, from, to) }
        auditSpillway(edge)
        auditDestination(edge)
        auditCoordinates(edge)
        auditLakeTransfer(edge)
    }

    private fun auditMissingPath(edge: EffectiveFlowEdge) {
        if (edge.annualVolumeM3 > 0.0) {
            unsupported += edge.id
            issues += "POSITIVE_FLOW_WITHOUT_SPATIAL_PATH:${edge.id}:${edge.type}:${edge.annualVolumeM3}"
        }
    }

    private fun auditSourceAndCells(edge: EffectiveFlowEdge) {
        val sourceCell = edge.from.removePrefix("cell:").toIntOrNull() ?: edge.parentCell
        if (sourceCell == null || edge.parentRasterPath.firstOrNull() != sourceCell ||
            (edge.from.startsWith("cell:") && edge.parentCell != sourceCell))
            issues += "SPATIAL_SOURCE_ENDPOINT_MISMATCH:${edge.id}:${edge.parentCell}:${edge.parentRasterPath.firstOrNull()}"
        edge.parentRasterPath.forEach { cell ->
            if (cell !in 0 until total) issues += "SPATIAL_PATH_CELL_OUT_OF_RANGE:${edge.id}:$cell"
        }
    }

    private fun auditTransition(edge: EffectiveFlowEdge, index: Int, from: Int, to: Int) {
        val dx = kotlin.math.abs(from % size - to % size)
        val dy = kotlin.math.abs(from / size - to / size)
        if (dx > 1 || dy > 1 || (dx == 0 && dy == 0)) issues += "SPATIAL_NON_ADJACENT_D8:${edge.id}:$from:$to"
        val declaredSpillwayStep = edge.type == "LAKE_OVERFLOW" && index == 0 &&
            graph.spillwayByLakeNode[edge.from] == (from to to)
        if (from in 0 until total && receivers[from] != to && !declaredSpillwayStep)
            issues += "SPATIAL_PATH_NOT_D8:${edge.id}:$from:$to"
        if (from in 0 until total && to in 0 until total) auditElevationTransition(edge, from, to)
    }

    private fun auditElevationTransition(edge: EffectiveFlowEdge, from: Int, to: Int) {
        val originalDelta = world.fields.height[to / size][to % size].toDouble() -
            world.fields.height[from / size][from % size].toDouble()
        if (originalDelta > 1e-8) {
            uphillOriginal++
            maxOriginalRise = maxOf(maxOriginalRise, originalDelta)
        }
        val surface = graph.conditionedElevationByCell.takeIf { it.size == total } ?: return
        val delta = surface[to] - surface[from]
        if (delta > 1e-8) {
            uphillConditioned++
            maxConditionedRise = maxOf(maxConditionedRise, delta)
        }
        if (delta > EffectiveHydrologyValidator.FLAT_ROUTING_TOLERANCE) {
            conditionedToleranceViolations++
            issues += "UPHILL_CONDITIONED_TRANSITION:${edge.id}:$from:$to:$delta"
        }
    }

    private fun auditSpillway(edge: EffectiveFlowEdge) {
        if (edge.type != "LAKE_OVERFLOW") return
        val transition = graph.spillwayByLakeNode[edge.from]
        val first = edge.parentRasterPath.take(2)
        if (transition == null || first != listOf(transition.first, transition.second) || edge.parentCell != transition.first)
            issues += "SPILLWAY_SOURCE_OR_TRANSITION_MISMATCH:${edge.id}:${first.joinToString(":")}"
        if (transition != null) auditDeclaredSpillway(edge, transition.first, transition.second)
    }

    private fun auditDeclaredSpillway(edge: EffectiveFlowEdge, spill: Int, outlet: Int) {
        val dx = kotlin.math.abs(spill % size - outlet % size)
        val dy = kotlin.math.abs(spill / size - outlet / size)
        if (dx > 1 || dy > 1 || (dx == 0 && dy == 0)) issues += "SPILLWAY_NOT_ADJACENT:${edge.id}:$spill:$outlet"
        val lake = graph.lakeEquilibria.firstOrNull { it.lakeNodeId == edge.from }
        if (lake == null || kotlin.math.abs(lake.surfaceElevationM - lake.spillwayElevationM) > 1e-8)
            issues += "SPILLWAY_EQUILIBRIUM_THRESHOLD_MISMATCH:${edge.id}"
        val lakeId = edge.from.substringAfterLast(':').toIntOrNull()
        val basin = lakeId?.let { id -> world.hydrology.basins.firstOrNull { it.id == id } }
        if (basin == null || basin.spillCell != spill || basin.outletCell != outlet ||
            kotlin.math.abs(basin.spillElevationMeters.toDouble() - (lake?.spillwayElevationM ?: Double.NaN)) > 1e-6)
            issues += "SPILLWAY_DOES_NOT_MATCH_SOURCE_BASIN:${edge.id}:$spill:$outlet"
    }

    private fun auditDestination(edge: EffectiveFlowEdge) {
        val expected = when {
            edge.to.startsWith("cell:") -> edge.to.substringAfter(':').toIntOrNull()
            edge.to.startsWith("ocean:") -> edge.to.substringAfter(':').toIntOrNull()
            edge.to.startsWith("boundary:") -> edge.to.substringAfter(':').toIntOrNull()
            else -> null
        } ?: return
        if (edge.parentRasterPath.lastOrNull() != expected)
            issues += "SPATIAL_DESTINATION_ENDPOINT_MISMATCH:${edge.id}:${edge.parentRasterPath.lastOrNull()}:$expected"
        if (edge.to.startsWith("ocean:") && expected in 0 until total &&
            world.fields.landMask[expected / size][expected % size]) issues += "OCEAN_ENDPOINT_IS_LAND:${edge.id}:$expected"
        if (edge.to.startsWith("boundary:")) auditBoundaryDestination(edge, expected)
    }

    private fun auditBoundaryDestination(edge: EffectiveFlowEdge, expected: Int) {
        val x = expected % size
        val y = expected / size
        if (x != 0 && y != 0 && x != size - 1 && y != size - 1)
            issues += "WORLD_BOUNDARY_ENDPOINT_IS_INTERIOR:${edge.id}:$expected"
        val source = edge.parentRasterPath.firstOrNull()
        if (source == null || source !in 0 until total || receivers[source] != -1)
            issues += "WORLD_BOUNDARY_ENDPOINT_HAS_RASTER_RECEIVER:${edge.id}:$source"
    }

    private fun auditCoordinates(edge: EffectiveFlowEdge) {
        if (edge.entryCoordinate != coordinate(edge.parentRasterPath.firstOrNull()))
            issues += "SPATIAL_ENTRY_COORDINATE_MISMATCH:${edge.id}"
        if (edge.exitCoordinate != coordinate(edge.parentRasterPath.lastOrNull()))
            issues += "SPATIAL_EXIT_COORDINATE_MISMATCH:${edge.id}"
    }

    private fun coordinate(cell: Int?): RasterCoordinate? =
        cell?.let { RasterCoordinate(it % size, it / size) }

    private fun auditLakeTransfer(edge: EffectiveFlowEdge) {
        if (edge.to in lakeNodes && edge.lakeSemantics == null) issues += "MISSING_LAKE_TRANSFER_SEMANTICS:${edge.id}"
        if (edge.to !in lakeNodes) return
        val actualLake = edge.parentRasterPath.lastOrNull()?.let { graph.floodedLakeByCell[it] }
        if (actualLake != edge.to)
            issues += "SPATIAL_PATH_WRONG_LAKE_DESTINATION:${edge.id}:${actualLake ?: "NONE"}:${edge.to}"
    }
}

/** Validates canonical graph identities, physical values, node balances and global balance. */
internal object EffectiveHydrologyGraphAuditor {
    fun validate(graph: EffectiveHydrologyGraphV1, absoluteToleranceM3: Double = 1.0): EffectiveHydrologyAudit {
        require(absoluteToleranceM3 >= 0.0 && absoluteToleranceM3.isFinite())
        val issues = mutableListOf<String>()
        val nodes = graph.nodes.associateBy { it.id }
        EffectiveHydrologyIdentityChecks.appendDuplicateIdentities(graph, nodes, issues)
        EffectiveHydrologyReferenceQuantityChecks.append(graph, nodes, issues)
        EffectiveHydrologyNodeContractChecks.append(graph, nodes, issues)
        EffectiveHydrologyLakeEquilibriumChecks.append(graph, absoluteToleranceM3, issues)
        val ledger = EffectiveHydrologyLedgerReconstruction.reconstruct(graph, nodes)
        val balances = EffectiveHydrologyNodeBalanceAudit.evaluate(graph, ledger, absoluteToleranceM3, issues)
        EffectiveHydrologyTopologyAudit.append(graph, nodes, issues)
        EffectiveHydrologyWorldBalanceAudit.append(graph, absoluteToleranceM3, issues)
        return EffectiveHydrologyAudit(issues.isEmpty(), issues.distinct(), balances)
    }
}

/** Record-level checks are sequenced to retain the established diagnostic ordering. */
internal object EffectiveHydrologyIdentityChecks {
    fun appendDuplicateIdentities(graph: EffectiveHydrologyGraphV1, nodes: Map<String, EffectiveHydrologyNode>, issues: MutableList<String>) {
        if (nodes.size != graph.nodes.size) issues += "DUPLICATE_NODE_ID"
        val edgeIds = graph.edges.map { it.id }
        if (edgeIds.toSet().size != edgeIds.size) issues += "DUPLICATE_EDGE_ID"
        val sourceIds = graph.sources.map { it.id }
        if (sourceIds.toSet().size != sourceIds.size) issues += "DUPLICATE_SOURCE_ID"
        val lossIds = graph.losses.map { it.id }
        if (lossIds.toSet().size != lossIds.size) issues += "DUPLICATE_LOSS_ID"
    }
}

internal object EffectiveHydrologyReferenceQuantityChecks {
    fun append(graph: EffectiveHydrologyGraphV1, nodes: Map<String, EffectiveHydrologyNode>, issues: MutableList<String>) {
        fun quantity(id: String, nodeId: String, value: Double, category: String) {
            if (nodeId !in nodes) issues += "INVALID_${category}_NODE:$id:$nodeId"
            if (!value.isFinite() || value < 0.0) issues += "INVALID_${category}_VOLUME:$id"
        }
        graph.edges.forEach { edge ->
            quantity(edge.id, edge.from, edge.annualVolumeM3, "EDGE_FROM")
            if (edge.to !in nodes) issues += "INVALID_EDGE_TO:${edge.id}:${edge.to}"
            if (edge.provenance.isBlank() || edge.type.isBlank()) issues += "MISSING_EDGE_PROVENANCE:${edge.id}"
        }
        graph.sources.forEach { quantity(it.id, it.nodeId, it.annualVolumeM3, "SOURCE") }
        graph.losses.forEach { quantity(it.id, it.nodeId, it.annualVolumeM3, "LOSS") }
    }
}

internal object EffectiveHydrologyNodeContractChecks {
    fun append(graph: EffectiveHydrologyGraphV1, nodes: Map<String, EffectiveHydrologyNode>, issues: MutableList<String>) {
        graph.nodes.forEach { node -> if (!node.storageChangeM3PerYear.isFinite()) issues += "INVALID_STORAGE_CHANGE:${node.id}" }
        if (graph.terminals.any { it !in nodes }) issues += "INVALID_TERMINAL_REFERENCE"
        graph.nodes.forEach { node ->
            if (node.storageChangeM3PerYear != 0.0) issues += "UNSUPPORTED_STORAGE_CHANGE:${node.id}"
            if (node.id in graph.terminals && node.kind !in setOf("OCEAN_OUTLET", "WORLD_BOUNDARY_OUTLET"))
                issues += "INVALID_TERMINAL_KIND:${node.id}:${node.kind}"
        }
    }
}

internal object EffectiveHydrologyLakeEquilibriumChecks {
    fun append(graph: EffectiveHydrologyGraphV1, absoluteToleranceM3: Double, issues: MutableList<String>) {
        val equilibriumLakeIds = graph.lakeEquilibria.map { it.lakeNodeId }
        if (equilibriumLakeIds.toSet().size != equilibriumLakeIds.size) issues += "DUPLICATE_LAKE_EQUILIBRIUM_RECORD"
        val lakeNodeIds = graph.nodes.filter { it.kind == "LAKE" || it.kind == "ENDORHEIC_LAKE" }.map { it.id }.toSet()
        appendLakeNodeIssues(equilibriumLakeIds, lakeNodeIds, issues)
        graph.lakeEquilibria.forEach { lake -> appendLakeRecordIssues(graph, lake, absoluteToleranceM3, issues) }
    }

    private fun appendLakeNodeIssues(
        equilibriumLakeIds: List<String>,
        lakeNodeIds: Set<String>,
        issues: MutableList<String>
    ) {
        (lakeNodeIds - equilibriumLakeIds.toSet()).forEach { issues += "MISSING_LAKE_EQUILIBRIUM:$it" }
        (equilibriumLakeIds.toSet() - lakeNodeIds).forEach { issues += "INVALID_LAKE_EQUILIBRIUM_NODE:$it" }
    }

    private fun appendLakeRecordIssues(
        graph: EffectiveHydrologyGraphV1,
        lake: LakeEquilibriumRecord,
        absoluteToleranceM3: Double,
        issues: MutableList<String>
    ) {
        if (!lake.surfaceElevationM.isFinite() || !lake.spillwayElevationM.isFinite() ||
            !lake.overflowM3PerYear.isFinite() || lake.overflowM3PerYear < 0.0) {
            issues += "INVALID_LAKE_EQUILIBRIUM:${lake.lakeNodeId}"
        }
        if (lake.surfaceElevationM > lake.spillwayElevationM + 1e-8) issues += "LAKE_ABOVE_SPILLWAY:${lake.lakeNodeId}"
        if (lake.spills && kotlin.math.abs(lake.surfaceElevationM - lake.spillwayElevationM) > 1e-8)
            issues += "SPILLING_LAKE_BELOW_SPILLWAY:${lake.lakeNodeId}"
        if (!lake.spills && lake.overflowM3PerYear > absoluteToleranceM3)
            issues += "NONSPILLING_LAKE_HAS_OVERFLOW:${lake.lakeNodeId}"
        val edgeOverflow = graph.edges.filter { it.from == lake.lakeNodeId && it.type == "LAKE_OVERFLOW" }
            .sumOf { it.annualVolumeM3 }
        if (kotlin.math.abs(edgeOverflow - lake.overflowM3PerYear) > absoluteToleranceM3)
            issues += "LAKE_OVERFLOW_EDGE_MISMATCH:${lake.lakeNodeId}"
    }
}

internal data class EffectiveHydrologyNodeLedger(
    val incoming: Map<String, Double>,
    val outgoing: Map<String, Double>,
    val sourceTotals: Map<String, Double>,
    val lossTotals: Map<String, Double>
)

/** Rebuilds the validation ledger directly from emitted graph records. */
internal object EffectiveHydrologyLedgerReconstruction {
    fun reconstruct(graph: EffectiveHydrologyGraphV1, nodes: Map<String, EffectiveHydrologyNode>): EffectiveHydrologyNodeLedger {
        val incoming = graph.nodes.associate { it.id to 0.0 }.toMutableMap()
        val outgoing = graph.nodes.associate { it.id to 0.0 }.toMutableMap()
        graph.edges.filter { it.from in nodes && it.to in nodes && it.annualVolumeM3.isFinite() && it.annualVolumeM3 >= 0.0 }
            .forEach { edge -> outgoing[edge.from] = outgoing.getValue(edge.from) + edge.annualVolumeM3; incoming[edge.to] = incoming.getValue(edge.to) + edge.annualVolumeM3 }
        val sourceTotals = graph.nodes.associate { it.id to 0.0 }.toMutableMap()
        graph.sources.filter { it.nodeId in nodes && it.annualVolumeM3.isFinite() && it.annualVolumeM3 >= 0.0 }
            .forEach { sourceTotals[it.nodeId] = sourceTotals.getValue(it.nodeId) + it.annualVolumeM3 }
        val lossTotals = graph.nodes.associate { it.id to 0.0 }.toMutableMap()
        graph.losses.filter { it.nodeId in nodes && it.annualVolumeM3.isFinite() && it.annualVolumeM3 >= 0.0 }
            .forEach { lossTotals[it.nodeId] = lossTotals.getValue(it.nodeId) + it.annualVolumeM3 }
        return EffectiveHydrologyNodeLedger(incoming, outgoing, sourceTotals, lossTotals)
    }
}

internal object EffectiveHydrologyNodeBalanceAudit {
    fun evaluate(
        graph: EffectiveHydrologyGraphV1,
        ledger: EffectiveHydrologyNodeLedger,
        absoluteToleranceM3: Double,
        issues: MutableList<String>
    ): List<EffectiveWaterBalance> = graph.nodes.map { node -> auditNode(graph, ledger, absoluteToleranceM3, issues, node) }

    private fun auditNode(
        graph: EffectiveHydrologyGraphV1,
        ledger: EffectiveHydrologyNodeLedger,
        absoluteToleranceM3: Double,
        issues: MutableList<String>,
        node: EffectiveHydrologyNode
    ): EffectiveWaterBalance {
        val terminalDischarge = if (node.id in graph.terminals) ledger.incoming.getValue(node.id) else 0.0
        val residual = ledger.incoming.getValue(node.id) + ledger.sourceTotals.getValue(node.id) - ledger.outgoing.getValue(node.id) -
            ledger.lossTotals.getValue(node.id) - node.storageChangeM3PerYear - terminalDischarge
        if (!residual.isFinite() || kotlin.math.abs(residual) > absoluteToleranceM3) issues += "NODE_BALANCE:${node.id}:$residual"
        if (kotlin.math.abs(residual) <= absoluteToleranceM3 && ledger.outgoing.getValue(node.id) == 0.0 &&
            ledger.lossTotals.getValue(node.id) == 0.0 && node.storageChangeM3PerYear == 0.0 && node.id !in graph.terminals &&
            ledger.incoming.getValue(node.id) + ledger.sourceTotals.getValue(node.id) > absoluteToleranceM3) issues += "UNEXPLAINED_TERMINAL:${node.id}"
        return EffectiveWaterBalance(node.id, ledger.incoming.getValue(node.id), ledger.sourceTotals.getValue(node.id),
            ledger.outgoing.getValue(node.id), ledger.lossTotals.getValue(node.id), node.storageChangeM3PerYear, residual)
    }
}

internal object EffectiveHydrologyTopologyAudit {
    fun append(graph: EffectiveHydrologyGraphV1, nodes: Map<String, EffectiveHydrologyNode>, issues: MutableList<String>) {
        val adjacency = graph.nodes.associate { it.id to mutableListOf<String>() }
        val indegree = graph.nodes.associate { it.id to 0 }.toMutableMap()
        graph.edges.filter { it.from in nodes && it.to in nodes }.forEach { edge ->
            adjacency.getValue(edge.from).add(edge.to)
            indegree[edge.to] = indegree.getValue(edge.to) + 1
        }
        graph.terminals.forEach { terminal ->
            if (graph.edges.any { it.from == terminal }) issues += "TERMINAL_HAS_OUTGOING_FLOW:$terminal"
        }
        val ready = java.util.PriorityQueue<String>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        var visited = 0
        while (ready.isNotEmpty()) {
            val id = ready.remove()
            visited++
            adjacency.getValue(id).forEach { receiver ->
                indegree[receiver] = indegree.getValue(receiver) - 1
                if (indegree.getValue(receiver) == 0) ready.add(receiver)
            }
        }
        if (visited != nodes.size) issues += "CYCLE:${nodes.size - visited} nodes remain in cyclic graph"
    }
}

internal object EffectiveHydrologyWorldBalanceAudit {
    fun append(graph: EffectiveHydrologyGraphV1, absoluteToleranceM3: Double, issues: MutableList<String>) {
        val worldResidual = graph.sources.sumOf { it.annualVolumeM3 } - graph.edges.filter { it.to in graph.terminals }.sumOf { it.annualVolumeM3 } -
            graph.losses.sumOf { it.annualVolumeM3 } - graph.nodes.sumOf { it.storageChangeM3PerYear }
        if (!worldResidual.isFinite() || kotlin.math.abs(worldResidual) > absoluteToleranceM3) issues += "WORLD_BALANCE:$worldResidual"
    }
}

/** Independently reconstructs physical source ownership from terrain and climate fields. */
internal object EffectiveHydrologyWorldSourceAuditor {
    /** Checks emitted source ownership against precipitation independently derived from terrain and climate fields. */
    fun validate(graph: EffectiveHydrologyGraphV1, world: GeneratedWorld, absoluteToleranceM3: Double = 1.0): EffectiveHydrologyAudit {
        val base = EffectiveHydrologyGraphAuditor.validate(graph, absoluteToleranceM3)
        val expected = mutableMapOf<Int, Double>()
        val area = world.hydrology.cellSizeMeters.toDouble().let { it * it }
        for (cell in 0 until world.size * world.size) {
            val y = cell / world.size
            val x = cell % world.size
            if (world.fields.landMask[y][x]) expected[cell] = world.fields.precipitationMmPerYear[y][x].toDouble() * area / 1000.0
        }
        val actual = mutableMapOf<Int, Double>()
        val issues = base.issues.toMutableList()
        graph.sources.forEach { source ->
            val cell = source.physicalCellId
            if (cell == null) issues += "SOURCE_MISSING_PHYSICAL_OWNER:${source.id}"
            else actual[cell] = actual.getOrDefault(cell, 0.0) + source.annualVolumeM3
        }
        val duplicateOwnershipRecords = graph.sources.mapNotNull { source -> source.physicalCellId?.let { it to source.type } }
            .groupingBy { it }.eachCount().filterValues { it > 1 }
        duplicateOwnershipRecords.keys.forEach { (cell, type) -> issues += "DUPLICATE_PHYSICAL_SOURCE_OWNER:$cell:$type" }
        expected.keys.filter { it !in actual }.forEach { issues += "OMITTED_PHYSICAL_SOURCE:$it" }
        actual.keys.filter { it !in expected }.forEach { issues += "UNEXPECTED_PHYSICAL_SOURCE:$it" }
        expected.forEach { (cell, amount) ->
            val emitted = actual[cell] ?: 0.0
            if (kotlin.math.abs(amount - emitted) > absoluteToleranceM3) issues += "PHYSICAL_SOURCE_MISMATCH:$cell:$amount:$emitted"
        }
        return EffectiveHydrologyAudit(issues.isEmpty(), issues.distinct(), base.balances)
    }
}
