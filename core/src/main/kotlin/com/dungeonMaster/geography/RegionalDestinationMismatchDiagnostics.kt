package com.dungeonMaster.geography

import com.dungeonMaster.geography.regionalstage.RegionalRoutingResult
import com.dungeonMaster.generation.GeneratedWorld

/** Produces the first deterministic child-to-parent destination mismatch trace. */
internal object RegionalDestinationMismatchDiagnostics {
    fun describe(
        drainage: RegionalDrainageResult,
        routingResult: RegionalRoutingResult,
        count: Int,
        physicalInventory: List<PhysicalCellInventory>,
        ownership: RegionOwnership,
        parentToChild: IntArray,
        graph: EffectiveHydrologyGraphV1,
        world: GeneratedWorld,
        size: Int,
        parentReceiver: IntArray,
        lakeIdByTerminalChild: Map<Int, String>,
        spatialPorts: List<SpatialBoundaryPort>,
        incomingTransfers: List<PhysicalBoundaryTransfer>,
        outgoingTransfers: List<PhysicalBoundaryTransfer>,
        region: RegionId
    ): String? {
        if (drainage.status == "PASS") return null
        fun terminal(start: Int): Int? {
            if (start !in drainage.downstream.indices || drainage.downstream.any { it < -1 }) return null
            var at = start
            var steps = 0
            while (at in drainage.downstream.indices && steps++ <= count) {
                val next = drainage.downstream[at]
                if (next == -1) return at
                if (next < 0) return null
                at = next
            }
            return null
        }

        val mismatch = (0 until count).firstOrNull { cell ->
            terminal(cell) != routingResult.expectedTerminalByChild[cell]
        } ?: return null
        val cell = mismatch
        val expectedTerminal = routingResult.expectedTerminalByChild[cell]
        val actualTerminal = terminal(cell)
        fun trace(start: Int): List<Int> {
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

        val expectedParents = physicalInventory.filter { item ->
            ownership.owner(item.cell) == region && item.precipitationM3PerYear > item.lossesM3PerYear &&
                routingResult.expectedTerminalByAnchor[parentToChild[item.cell]] == expectedTerminal
        }.map { it.cell }.toSet()
        val parentRoutes = expectedParents.sorted().joinToString(";") { parent ->
            val anchor = parentToChild[parent]
            "$parent@$anchor=>${routingResult.expectedTerminalByAnchor[anchor]}/actual:${terminal(anchor)}"
        }
        val observedPath = trace(cell).joinToString(";") { child ->
            val next = drainage.downstream[child]
            "$child>${if (next < 0) "TERM" else next}${if (routingResult.mandatoryDownstream[child] == next) "!" else ""}"
        }
        val actualParents = physicalInventory.filter { item ->
            ownership.owner(item.cell) == region && item.precipitationM3PerYear > item.lossesM3PerYear &&
                actualTerminal != null && terminal(parentToChild[item.cell]) == actualTerminal
        }.map { it.cell }.toSet()
        var at = cell
        var incompatible: String? = null
        val seen = hashSetOf<Int>()
        while (at in drainage.downstream.indices && seen.add(at)) {
            val to = drainage.downstream[at]
            if (to < 0) break
            if (routingResult.expectedTerminalByChild[at] != routingResult.expectedTerminalByChild[to]) {
                incompatible = "$at->$to"; break
            }
            at = to
        }
        return "Destination mismatch child=$cell expectedTerminal=$expectedTerminal actualTerminal=$actualTerminal " +
            "localRunoff=${routingResult.localRunoff.getOrElse(cell) { Double.NaN }} importedFlow=${routingResult.imported[cell] ?: 0.0} " +
            "zoneAnchor=${routingResult.zoneAnchorByChild.getOrElse(cell) { -1 }} physicalSources=${
                routingResult.physicalSourceParentsByChild.getOrElse(
                    cell
                ) { emptySet() }.sorted()
            } " +
            "expectedParentSources=${expectedParents.sorted()} actualParentSources=${actualParents.sorted()} " +
            "sourceRoutes=[$parentRoutes] actualPath=[$observedPath] " +
            "childParents=${parentToChild.indices.filter { parentToChild[it] == cell }.take(12).map { parent ->
                "$parent(land=${world.fields.landMask[parent / size][parent % size]},lake=${graph.floodedLakeByCell[parent]},receiver=${parentReceiver[parent]})"
            }} lakeTerminal=${lakeIdByTerminalChild[cell]} zoneAnchor=${routingResult.zoneAnchorByChild[cell]} " +
            "portsAtChild=${spatialPorts.filter { routingResult.portChildByTransferId[it.parentTransferId] == cell }.map { port -> "${port.crossingId}:${if (port.sourceRegion == region) "OUT" else "IN"}:${port.parentFromCell}->${port.parentToCell}" }} " +
            "incomingAtChild=${incomingTransfers.filter { routingResult.portChildByTransferId[it.id] == cell }.map { "${it.id}:${it.fromCell}->${it.toCell}" }} " +
            "outgoingAtChild=${outgoingTransfers.filter { routingResult.portChildByTransferId[it.id] == cell }.map { "${it.id}:${it.fromCell}->${it.toCell}" }} terminal=${cell in routingResult.terminals} " +
            "unexpectedParentSources=${(actualParents - expectedParents).sorted()} " +
            "missingParentSources=${(expectedParents - actualParents).sorted()} firstIncompatibleChildEdge=${incompatible ?: "NONE"}"
    }
}
