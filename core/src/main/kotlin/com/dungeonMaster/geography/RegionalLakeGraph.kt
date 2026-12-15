package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

/** Typed edges keep shoreline entry and spillway flow distinct from ordinary D8 drainage. */
enum class RegionalLakeEdgeKind { LAND_DRAINAGE, SHORELINE_INFLOW, SPILLWAY_OUTFLOW, LAKE_CASCADE, PHYSICAL_PORT }

/** Typed terminal identity prevents separate shoreline cells from becoming separate lakes. */
sealed interface RegionalRouteDestination {
    data class LandCell(val childCell: Int) : RegionalRouteDestination
    data class LogicalLake(val lakeId: String) : RegionalRouteDestination
    data class PhysicalPort(val crossingId: String) : RegionalRouteDestination
}

object RegionalLakeDestinationResolver {
    /** Resolves a parent route to its first logical lake; cycles and invalid receivers fail closed. */
    fun resolve(startParentCell: Int, receivers: IntArray, floodedLakeByCell: Map<Int, String>): RegionalRouteDestination? {
        if (startParentCell !in receivers.indices) return null
        val seen = hashSetOf<Int>()
        var cell = startParentCell
        while (cell in receivers.indices && seen.add(cell)) {
            floodedLakeByCell[cell]?.let { node ->
                val lakeId = node.removePrefix("lake-node:")
                if (lakeId.isNotBlank() && lakeId != node) return RegionalRouteDestination.LogicalLake(lakeId)
                return null
            }
            val next = receivers[cell]
            if (next < 0 || next !in receivers.indices) return null
            cell = next
        }
        return null
    }
}

data class RegionalLakeGraphEdge(
    val id: String,
    val fromNode: String,
    val toNode: String,
    val kind: RegionalLakeEdgeKind,
    val annualVolumeM3PerYear: Double
)

data class RegionalLakeGraph(
    val nodes: Set<String>,
    val edges: List<RegionalLakeGraphEdge>
)

data class RegionalLakeGraphValidation(val valid: Boolean, val issues: List<String>)

data class LakeSpillwayProfileValidation(val valid: Boolean, val issues: List<String>)

/** Measures a cascade spillway crossing without double-counting same-cell shoreline inflows. */
object LakeCascadePortFlowResolver {
    fun measuredOutflow(
        ordinaryL1AccumulationM3PerYear: Double,
        sourceReconstructedCascadeM3PerYear: Double,
        sourceLakeTerminalAtCrossing: Boolean
    ): Double {
        require(ordinaryL1AccumulationM3PerYear.isFinite() && ordinaryL1AccumulationM3PerYear >= 0.0)
        require(sourceReconstructedCascadeM3PerYear.isFinite() && sourceReconstructedCascadeM3PerYear >= 0.0)
        return if (sourceLakeTerminalAtCrossing) sourceReconstructedCascadeM3PerYear
        else ordinaryL1AccumulationM3PerYear + sourceReconstructedCascadeM3PerYear
    }
}

/** Validates a physical lake-surface-to-outlet profile without changing its authoritative endpoint. */
object LakeSpillwayProfileValidator {
    fun validate(surfaceElevationM: Double, profileElevationsM: List<Double>, toleranceM: Double = 1e-9): LakeSpillwayProfileValidation {
        require(surfaceElevationM.isFinite() && toleranceM >= 0.0 && toleranceM.isFinite())
        val issues = mutableListOf<String>()
        if (profileElevationsM.isEmpty()) return LakeSpillwayProfileValidation(false, listOf("EMPTY_SPILLWAY_PROFILE"))
        if (profileElevationsM.any { !it.isFinite() }) return LakeSpillwayProfileValidation(false, listOf("NONFINITE_SPILLWAY_PROFILE"))
        if (kotlin.math.abs(profileElevationsM.first() - surfaceElevationM) > toleranceM)
            issues += "SPILLWAY_PROFILE_DOES_NOT_START_AT_AUTHORITATIVE_SURFACE:${profileElevationsM.first()}:$surfaceElevationM"
        profileElevationsM.zipWithNext().forEachIndexed { index, (upstream, downstream) ->
            if (downstream > upstream + toleranceM)
                issues += "INVALID_DOWNSTREAM_SPILLWAY_ELEVATION:$index:$upstream:$downstream"
        }
        return LakeSpillwayProfileValidation(issues.isEmpty(), issues)
    }
}

/** Graph checks for the stitched graph after standing-water interiors collapse to logical lake nodes. */
object RegionalLakeGraphValidator {
    fun validate(
        graph: RegionalLakeGraph,
        authoritativeOutletByLake: Map<String, String?> = emptyMap(),
        authoritativeLakeByInflowSource: Map<String, String> = emptyMap()
    ): RegionalLakeGraphValidation {
        // Issue emission order is the diagnostic contract: duplicates, per-edge
        // contracts, authoritative outlets, authoritative inflows, then cycles.
        val issues = mutableListOf<String>()
        issues += duplicateEdgeIssues(graph.edges)
        issues += edgeContractIssues(graph)
        issues += authoritativeOutletIssues(graph, authoritativeOutletByLake)
        issues += authoritativeInflowIssues(graph, authoritativeLakeByInflowSource)
        issues += cycleIssues(graph)
        return RegionalLakeGraphValidation(issues.isEmpty(), issues)
    }

    private fun duplicateEdgeIssues(edges: List<RegionalLakeGraphEdge>): List<String> =
        edges.groupBy { it.id }.filterValues { it.size != 1 }.map { (id, duplicates) ->
            "DUPLICATE_EDGE:$id:${duplicates.size}"
        }

    private fun edgeContractIssues(graph: RegionalLakeGraph): List<String> =
        graph.edges.flatMap { edge -> edgeIssues(edge, graph.nodes) }

    private fun edgeIssues(edge: RegionalLakeGraphEdge, nodes: Set<String>): List<String> {
        val issues = mutableListOf<String>()
        if (edge.fromNode !in nodes) issues += "MISSING_SOURCE_NODE:${edge.id}:${edge.fromNode}"
        if (edge.toNode !in nodes) issues += "MISSING_DESTINATION_NODE:${edge.id}:${edge.toNode}"
        if (!edge.annualVolumeM3PerYear.isFinite() || edge.annualVolumeM3PerYear < 0.0)
            issues += "INVALID_EDGE_VOLUME:${edge.id}:${edge.annualVolumeM3PerYear}"
        if (edge.fromNode == edge.toNode) issues += "SELF_EDGE:${edge.id}:${edge.fromNode}"
        if (edge.kind == RegionalLakeEdgeKind.SHORELINE_INFLOW && !edge.toNode.startsWith("lake-node:"))
            issues += "INVALID_LAKE_INFLOW_DESTINATION:${edge.id}:${edge.toNode}"
        if (edge.kind == RegionalLakeEdgeKind.SPILLWAY_OUTFLOW && !edge.fromNode.startsWith("lake-node:"))
            issues += "INVALID_SPILLWAY_SOURCE:${edge.id}:${edge.fromNode}"
        if (edge.kind == RegionalLakeEdgeKind.LAKE_CASCADE &&
            (!edge.fromNode.startsWith("lake-node:") || !edge.toNode.startsWith("lake-node:")))
            issues += "INVALID_LAKE_CASCADE:${edge.id}:${edge.fromNode}->${edge.toNode}"
        return issues
    }

    private fun authoritativeOutletIssues(graph: RegionalLakeGraph, authoritativeOutletByLake: Map<String, String?>): List<String> {
        val issues = mutableListOf<String>()
        authoritativeOutletByLake.toSortedMap().forEach { (lakeId, destination) ->
            val lakeNode = "lake-node:$lakeId"
            val outletEdges = graph.edges.filter { it.fromNode == lakeNode &&
                it.kind in setOf(RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, RegionalLakeEdgeKind.LAKE_CASCADE) }
            if (destination == null && outletEdges.isNotEmpty())
                issues += "UNAUTHORIZED_SECONDARY_SPILLWAY:$lakeId:${outletEdges.map { it.id }.sorted()}"
            if (destination != null && outletEdges.count { it.toNode == destination } != 1)
                issues += "AUTHORITATIVE_OUTLET_MISMATCH:$lakeId:expected=$destination:actual=${outletEdges.map { it.toNode }.sorted()}"
            if (outletEdges.size > 1) issues += "MULTIPLE_LAKE_OUTLETS:$lakeId:${outletEdges.map { it.id }.sorted()}"
        }
        return issues
    }

    private fun authoritativeInflowIssues(graph: RegionalLakeGraph, authoritativeLakeByInflowSource: Map<String, String>): List<String> {
        val issues = mutableListOf<String>()
        authoritativeLakeByInflowSource.toSortedMap().forEach { (source, lakeId) ->
            val expectedLakeNode = "lake-node:$lakeId"
            if (graph.edges.none { it.fromNode == source && it.toNode == expectedLakeNode &&
                    it.kind == RegionalLakeEdgeKind.SHORELINE_INFLOW })
                issues += "RIVER_BYPASSES_AUTHORITATIVE_LAKE:$source:$lakeId"
        }
        return issues
    }

    private fun cycleIssues(graph: RegionalLakeGraph): List<String> {
        val outgoing = graph.edges.groupBy { it.fromNode }
        val indegree = graph.nodes.associateWith { 0 }.toMutableMap()
        graph.edges.filter { it.fromNode in indegree && it.toNode in indegree }.forEach { edge ->
            indegree[edge.toNode] = indegree.getValue(edge.toNode) + 1
        }
        val ready = java.util.PriorityQueue<String>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        var visited = 0
        while (ready.isNotEmpty()) {
            val node = ready.remove(); visited++
            outgoing[node].orEmpty().forEach { edge ->
                if (edge.toNode !in indegree) return@forEach
                indegree[edge.toNode] = indegree.getValue(edge.toNode) - 1
                if (indegree.getValue(edge.toNode) == 0) ready += edge.toNode
            }
        }
        return if (visited != graph.nodes.size)
            listOf("EFFECTIVE_DRAINAGE_CYCLE:${graph.nodes.filter { indegree[it]!! > 0 }.sorted()}")
        else emptyList()
    }
}
