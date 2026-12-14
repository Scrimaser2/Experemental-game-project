package com.dungeonMaster.geography

import com.dungeonMaster.geography.regionalstage.RegionalRoutingResult
import com.dungeonMaster.generation.GeneratedWorld

/** Produces the first deterministic child-to-parent destination mismatch trace. */
internal object RegionalDestinationMismatchDiagnostics {
    fun describe(input: RegionalDestinationMismatchInput): String? =
        RegionalDestinationMismatchWorkspace(input).describe()
}

internal data class RegionalDestinationMismatchInput(
    val drainage: RegionalDrainageResult,
    val routingResult: RegionalRoutingResult,
    val count: Int,
    val physicalInventory: List<PhysicalCellInventory>,
    val ownership: RegionOwnership,
    val parentToChild: IntArray,
    val graph: EffectiveHydrologyGraphV1,
    val world: GeneratedWorld,
    val size: Int,
    val parentReceiver: IntArray,
    val lakeIdByTerminalChild: Map<Int, String>,
    val spatialPorts: List<SpatialBoundaryPort>,
    val incomingTransfers: List<PhysicalBoundaryTransfer>,
    val outgoingTransfers: List<PhysicalBoundaryTransfer>,
    val region: RegionId
)

/** Owns per-diagnostic traversal and formatting for one failed regional drainage result. */
private class RegionalDestinationMismatchWorkspace(private val input: RegionalDestinationMismatchInput) {
    private val drainage = input.drainage
    private val routingResult = input.routingResult

    fun describe(): String? {
        if (drainage.status == "PASS") return null
        val cell = (0 until input.count).firstOrNull { start ->
            terminal(start) != routingResult.expectedTerminalByChild[start]
        } ?: return null
        val expectedTerminal = routingResult.expectedTerminalByChild[cell]
        val actualTerminal = terminal(cell)
        val expectedParents = expectedParents(expectedTerminal)
        val actualParents = actualParents(actualTerminal)
        return formatDiagnostic(cell, expectedTerminal, actualTerminal, expectedParents, actualParents,
            parentRoutes(expectedParents), observedPath(cell), firstIncompatibleEdge(cell))
    }

    private fun terminal(start: Int): Int? {
        if (start !in drainage.downstream.indices || drainage.downstream.any { it < -1 }) return null
        var at = start
        var steps = 0
        while (at in drainage.downstream.indices && steps++ <= input.count) {
            val next = drainage.downstream[at]
            if (next == -1) return at
            if (next < 0) return null
            at = next
        }
        return null
    }

    private fun trace(start: Int): List<Int> {
        val path = mutableListOf<Int>()
        val seen = hashSetOf<Int>()
        var at = start
        while (at in drainage.downstream.indices && seen.add(at) && path.size <= drainage.downstream.size) {
            path += at
            val next = drainage.downstream[at]
            if (next < 0) break
            at = next
        }
        return path
    }

    private fun expectedParents(expectedTerminal: Int): Set<Int> = input.physicalInventory.filter { item ->
        input.ownership.owner(item.cell) == input.region && item.precipitationM3PerYear > item.lossesM3PerYear &&
            routingResult.expectedTerminalByAnchor[input.parentToChild[item.cell]] == expectedTerminal
    }.map { it.cell }.toSet()

    private fun actualParents(actualTerminal: Int?): Set<Int> = input.physicalInventory.filter { item ->
        input.ownership.owner(item.cell) == input.region && item.precipitationM3PerYear > item.lossesM3PerYear &&
            actualTerminal != null && terminal(input.parentToChild[item.cell]) == actualTerminal
    }.map { it.cell }.toSet()

    private fun parentRoutes(expectedParents: Set<Int>): String = expectedParents.sorted().joinToString(";") { parent ->
        val anchor = input.parentToChild[parent]
        "$parent@$anchor=>${routingResult.expectedTerminalByAnchor[anchor]}/actual:${terminal(anchor)}"
    }

    private fun observedPath(cell: Int): String = trace(cell).joinToString(";") { child ->
        val next = drainage.downstream[child]
        "$child>${if (next < 0) "TERM" else next}${if (routingResult.mandatoryDownstream[child] == next) "!" else ""}"
    }

    private fun firstIncompatibleEdge(cell: Int): String? {
        var at = cell
        val seen = hashSetOf<Int>()
        while (at in drainage.downstream.indices && seen.add(at)) {
            val to = drainage.downstream[at]
            if (to < 0) break
            if (routingResult.expectedTerminalByChild[at] != routingResult.expectedTerminalByChild[to]) return "$at->$to"
            at = to
        }
        return null
    }

    private fun formatDiagnostic(
        cell: Int,
        expectedTerminal: Int,
        actualTerminal: Int?,
        expectedParents: Set<Int>,
        actualParents: Set<Int>,
        parentRoutes: String,
        observedPath: String,
        incompatible: String?
    ): String {
        val physicalSources = routingResult.physicalSourceParentsByChild.getOrElse(cell) { emptySet() }.sorted()
        val childParents = input.parentToChild.indices.filter { input.parentToChild[it] == cell }.take(12).map { parent ->
            "$parent(land=${input.world.fields.landMask[parent / input.size][parent % input.size]}," +
                "lake=${input.graph.floodedLakeByCell[parent]},receiver=${input.parentReceiver[parent]})"
        }
        val ports = input.spatialPorts.filter { routingResult.portChildByTransferId[it.parentTransferId] == cell }
            .map { port -> "${port.crossingId}:${if (port.sourceRegion == input.region) "OUT" else "IN"}:" +
                "${port.parentFromCell}->${port.parentToCell}" }
        val incoming = input.incomingTransfers.filter { routingResult.portChildByTransferId[it.id] == cell }
            .map { "${it.id}:${it.fromCell}->${it.toCell}" }
        val outgoing = input.outgoingTransfers.filter { routingResult.portChildByTransferId[it.id] == cell }
            .map { "${it.id}:${it.fromCell}->${it.toCell}" }
        return "Destination mismatch child=$cell expectedTerminal=$expectedTerminal actualTerminal=$actualTerminal " +
            "localRunoff=${routingResult.localRunoff.getOrElse(cell) { Double.NaN }} importedFlow=${routingResult.imported[cell] ?: 0.0} " +
            "zoneAnchor=${routingResult.zoneAnchorByChild.getOrElse(cell) { -1 }} physicalSources=$physicalSources " +
            "expectedParentSources=${expectedParents.sorted()} actualParentSources=${actualParents.sorted()} " +
            "sourceRoutes=[$parentRoutes] actualPath=[$observedPath] childParents=$childParents " +
            "lakeTerminal=${input.lakeIdByTerminalChild[cell]} zoneAnchor=${routingResult.zoneAnchorByChild[cell]} " +
            "portsAtChild=$ports incomingAtChild=$incoming outgoingAtChild=$outgoing " +
            "terminal=${cell in routingResult.terminals} unexpectedParentSources=${(actualParents - expectedParents).sorted()} " +
            "missingParentSources=${(expectedParents - actualParents).sorted()} " +
            "firstIncompatibleChildEdge=${incompatible ?: "NONE"}"
    }
}
