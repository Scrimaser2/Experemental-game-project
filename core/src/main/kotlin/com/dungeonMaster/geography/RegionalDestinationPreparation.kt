package com.dungeonMaster.geography

internal data class RegionalBoundaryFlowInputs(
    val terminals: LinkedHashSet<Int>,
    val expectedByTerminalM3PerYear: LinkedHashMap<Int, Double>,
    val importedFlowM3PerYear: LinkedHashMap<Int, Double>,
    val importedByPortM3PerYear: LinkedHashMap<String, Double>
)

/** Adds generic physical boundary terminals, expected volumes and imported edge flow. */
internal object RegionalBoundaryFlowPreparation {
    fun prepare(
        graph: EffectiveHydrologyGraphV1,
        partition: RegionalPartitionResult,
        region: RegionId,
        parentToChild: IntArray,
        initialLakeTerminals: Collection<Int>,
        outgoingTransfers: List<PhysicalBoundaryTransfer>,
        incomingTransfers: List<PhysicalBoundaryTransfer>,
        transitSegments: List<RegionalTransitSegment>,
        crossingChild: Map<String, Int>,
        portChildByTransferId: Map<String, Int>
    ): RegionalBoundaryFlowInputs {
        val terminals = linkedSetOf<Int>()
        terminals.addAll(initialLakeTerminals)
        val expectedByTerminal = linkedMapOf<Int, Double>()
        outgoingTransfers.sortedBy { it.id }.forEach { transfer ->
            val child = portChildByTransferId.getValue(transfer.id)
            terminals += child
            expectedByTerminal[child] = (expectedByTerminal[child] ?: 0.0) + transfer.annualVolumeM3
        }
        // Transit ports are spatial nodes. Their inherited flow is injected at the incoming
        // crossing and discharged at the next crossing; the ownership edge itself is not re-added.
        transitSegments.forEach { segment ->
            val exit = crossingChild[segment.toPortId] ?: error("Missing transit exit ${segment.toPortId}")
            terminals += exit
            expectedByTerminal[exit] = (expectedByTerminal[exit] ?: 0.0) + segment.annualVolumeM3PerYear
        }
        // Existing effective terminal graph nodes are valid outlets for world/ocean edges with no region crossing.
        graph.edges.filter { edge ->
            edge.type in setOf("OCEAN_DISCHARGE", "WORLD_BOUNDARY_DISCHARGE") && edge.parentCell != null &&
                edge.parentCell in parentToChild.indices && partition.ownership.owner(edge.parentCell) == region && edge.annualVolumeM3 > 0.0
        }.forEach { edge ->
            val child = parentToChild[edge.parentCell!!]
            terminals += child
            expectedByTerminal[child] = (expectedByTerminal[child] ?: 0.0) + edge.annualVolumeM3
        }
        val imported = linkedMapOf<Int, Double>()
        val importedByPort = linkedMapOf<String, Double>()
        incomingTransfers.sortedBy { it.id }.forEach { transfer ->
            val child = portChildByTransferId.getValue(transfer.id)
            imported[child] = (imported[child] ?: 0.0) + transfer.annualVolumeM3
            val sequence = transfer.crossings.lastIndex.coerceAtLeast(0)
            importedByPort["${transfer.id}#crossing:$sequence"] = transfer.annualVolumeM3
        }
        transitSegments.forEach { segment ->
            val entry = crossingChild[segment.fromPortId] ?: error("Missing transit entry ${segment.fromPortId}")
            imported[entry] = (imported[entry] ?: 0.0) + segment.annualVolumeM3PerYear
            importedByPort[segment.fromPortId] = segment.annualVolumeM3PerYear
        }
        return RegionalBoundaryFlowInputs(terminals, expectedByTerminal, imported, importedByPort)
    }
}

/** Adds parent drainage endpoints after explicit transfer and spillway terminals are prepared. */
internal object RegionalParentTerminalPreparation {
    fun append(
        terminals: MutableSet<Int>,
        regionParentCells: List<Int>,
        receiver: IntArray,
        parentToChild: IntArray,
        landMask: Array<BooleanArray>,
        parentRasterSize: Int,
        partition: RegionalPartitionResult,
        region: RegionId,
        outgoingTransfers: List<PhysicalBoundaryTransfer>
    ) {
        for (parentCell in regionParentCells) {
            val child = parentToChild[parentCell]
            val next = receiver[parentCell]
            if ((!landMask[parentCell / parentRasterSize][parentCell % parentRasterSize] || next !in receiver.indices ||
                    partition.ownership.owner(next) != region ||
                    !landMask[next / parentRasterSize][next % parentRasterSize]) &&
                outgoingTransfers.none { it.fromCell == parentCell }
            ) terminals += child
        }
    }
}

/** Resolves the terminal reached by every route anchor from authoritative parent topology. */
internal object RegionalParentDestinationPreparation {
    fun prepare(
        zoneAnchorByChild: IntArray,
        parentCellByAnchor: IntArray,
        regionParentCells: List<Int>,
        receiver: IntArray,
        partition: RegionalPartitionResult,
        region: RegionId,
        parentToChild: IntArray,
        terminals: Set<Int>,
        outgoingTransfers: List<PhysicalBoundaryTransfer>,
        portChildByTransferId: Map<String, Int>,
        graph: EffectiveHydrologyGraphV1,
        landMask: Array<BooleanArray>,
        size: Int
    ): LinkedHashMap<Int, Int> {
        val expectedTerminalByAnchor = linkedMapOf<Int, Int>()
        for (anchor in zoneAnchorByChild.distinct()) {
            val parentStart = parentCellByAnchor[anchor]
            if (parentStart !in receiver.indices) continue
            if (graph.floodedLakeByCell.containsKey(parentStart)) {
                expectedTerminalByAnchor[anchor] = parentToChild[parentStart]
                continue
            }
            var parent = parentStart
            val seen = hashSetOf<Int>()
            while (parent in receiver.indices && seen.add(parent)) {
                val next = receiver[parent]
                val lakeDestination = graph.floodedLakeByCell[next]?.removePrefix("lake-node:")
                if (lakeDestination != null && partition.ownership.owner(next) == region) {
                    expectedTerminalByAnchor[anchor] = parentToChild[next]
                    break
                }
                if (!landMask[parent / size][parent % size] || next !in receiver.indices ||
                    partition.ownership.owner(next) != region || !landMask[next / size][next % size]
                ) {
                    val exit = outgoingTransfers.firstOrNull { it.fromCell == parent }
                    val destination = exit?.let { portChildByTransferId[it.id] }
                        ?: parentToChild[parent].takeIf { it >= 0 && it in terminals }
                    if (destination != null) expectedTerminalByAnchor[anchor] = destination
                    break
                }
                parent = next
            }
        }
        return expectedTerminalByAnchor
    }

}
