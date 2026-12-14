package com.dungeonMaster.geography

internal data class RegionalBoundaryFlowInputs(
    val terminals: LinkedHashSet<Int>,
    val expectedByTerminalM3PerYear: LinkedHashMap<Int, Double>,
    val importedFlowM3PerYear: LinkedHashMap<Int, Double>,
    val importedByPortM3PerYear: LinkedHashMap<String, Double>
)

internal data class RegionalBoundaryFlowRequest(
    val graph: EffectiveHydrologyGraphV1,
    val partition: RegionalPartitionResult,
    val region: RegionId,
    val parentToChild: IntArray,
    val initialLakeTerminals: Collection<Int>,
    val outgoingTransfers: List<PhysicalBoundaryTransfer>,
    val incomingTransfers: List<PhysicalBoundaryTransfer>,
    val transitSegments: List<RegionalTransitSegment>,
    val crossingChild: Map<String, Int>,
    val portChildByTransferId: Map<String, Int>
)

/** Adds generic physical boundary terminals, expected volumes and imported edge flow. */
internal object RegionalBoundaryFlowPreparation {
    fun prepare(request: RegionalBoundaryFlowRequest): RegionalBoundaryFlowInputs {
        val graph = request.graph
        val partition = request.partition
        val region = request.region
        val parentToChild = request.parentToChild
        val outgoingTransfers = request.outgoingTransfers
        val incomingTransfers = request.incomingTransfers
        val transitSegments = request.transitSegments
        val crossingChild = request.crossingChild
        val portChildByTransferId = request.portChildByTransferId
        val terminals = linkedSetOf<Int>()
        terminals.addAll(request.initialLakeTerminals)
        val expectedByTerminal = linkedMapOf<Int, Double>()
        appendOutgoingExpectations(outgoingTransfers, portChildByTransferId, terminals, expectedByTerminal)
        // Transit ports are spatial nodes. Their inherited flow is injected at the incoming
        // crossing and discharged at the next crossing; the ownership edge itself is not re-added.
        appendTransitExpectations(transitSegments, crossingChild, terminals, expectedByTerminal)
        // Existing effective terminal graph nodes are valid outlets for world/ocean edges with no region crossing.
        appendGraphTerminalExpectations(graph, partition, region, parentToChild, terminals, expectedByTerminal)
        val imported = linkedMapOf<Int, Double>()
        val importedByPort = linkedMapOf<String, Double>()
        appendIncomingImports(incomingTransfers, portChildByTransferId, imported, importedByPort)
        appendTransitImports(transitSegments, crossingChild, imported, importedByPort)
        return RegionalBoundaryFlowInputs(terminals, expectedByTerminal, imported, importedByPort)
    }

    private fun appendOutgoingExpectations(
        transfers: List<PhysicalBoundaryTransfer>,
        portChildByTransferId: Map<String, Int>,
        terminals: MutableSet<Int>,
        expectedByTerminal: MutableMap<Int, Double>
    ) {
        transfers.sortedBy { it.id }.forEach { transfer ->
            val child = portChildByTransferId.getValue(transfer.id)
            terminals += child
            expectedByTerminal[child] = (expectedByTerminal[child] ?: 0.0) + transfer.annualVolumeM3
        }
    }

    private fun appendTransitExpectations(
        transitSegments: List<RegionalTransitSegment>,
        crossingChild: Map<String, Int>,
        terminals: MutableSet<Int>,
        expectedByTerminal: MutableMap<Int, Double>
    ) {
        transitSegments.forEach { segment ->
            val exit = crossingChild[segment.toPortId] ?: error("Missing transit exit ${segment.toPortId}")
            terminals += exit
            expectedByTerminal[exit] = (expectedByTerminal[exit] ?: 0.0) + segment.annualVolumeM3PerYear
        }
    }

    private fun appendGraphTerminalExpectations(
        graph: EffectiveHydrologyGraphV1,
        partition: RegionalPartitionResult,
        region: RegionId,
        parentToChild: IntArray,
        terminals: MutableSet<Int>,
        expectedByTerminal: MutableMap<Int, Double>
    ) {
        graph.edges.filter { edge ->
            edge.type in setOf("OCEAN_DISCHARGE", "WORLD_BOUNDARY_DISCHARGE") && edge.parentCell != null &&
                edge.parentCell in parentToChild.indices && partition.ownership.owner(edge.parentCell) == region && edge.annualVolumeM3 > 0.0
        }.forEach { edge ->
            val child = parentToChild[edge.parentCell!!]
            terminals += child
            expectedByTerminal[child] = (expectedByTerminal[child] ?: 0.0) + edge.annualVolumeM3
        }
    }

    private fun appendIncomingImports(
        transfers: List<PhysicalBoundaryTransfer>,
        portChildByTransferId: Map<String, Int>,
        imported: MutableMap<Int, Double>,
        importedByPort: MutableMap<String, Double>
    ) {
        transfers.sortedBy { it.id }.forEach { transfer ->
            val child = portChildByTransferId.getValue(transfer.id)
            imported[child] = (imported[child] ?: 0.0) + transfer.annualVolumeM3
            val sequence = transfer.crossings.lastIndex.coerceAtLeast(0)
            importedByPort["${transfer.id}#crossing:$sequence"] = transfer.annualVolumeM3
        }
    }

    private fun appendTransitImports(
        transitSegments: List<RegionalTransitSegment>,
        crossingChild: Map<String, Int>,
        imported: MutableMap<Int, Double>,
        importedByPort: MutableMap<String, Double>
    ) {
        transitSegments.forEach { segment ->
            val entry = crossingChild[segment.fromPortId] ?: error("Missing transit entry ${segment.fromPortId}")
            imported[entry] = (imported[entry] ?: 0.0) + segment.annualVolumeM3PerYear
            importedByPort[segment.fromPortId] = segment.annualVolumeM3PerYear
        }
    }
}

internal data class RegionalParentTerminalRequest(
    val terminals: MutableSet<Int>,
    val regionParentCells: List<Int>,
    val receiver: IntArray,
    val parentToChild: IntArray,
    val landMask: Array<BooleanArray>,
    val parentRasterSize: Int,
    val partition: RegionalPartitionResult,
    val region: RegionId,
    val outgoingTransfers: List<PhysicalBoundaryTransfer>
)

/** Adds parent drainage endpoints after explicit transfer and spillway terminals are prepared. */
internal object RegionalParentTerminalPreparation {
    fun append(request: RegionalParentTerminalRequest) {
        for (parentCell in request.regionParentCells) {
            val child = request.parentToChild[parentCell]
            val next = request.receiver[parentCell]
            if ((!request.landMask[parentCell / request.parentRasterSize][parentCell % request.parentRasterSize] ||
                    next !in request.receiver.indices || request.partition.ownership.owner(next) != request.region ||
                    !request.landMask[next / request.parentRasterSize][next % request.parentRasterSize]) &&
                request.outgoingTransfers.none { it.fromCell == parentCell }
            ) request.terminals += child
        }
    }
}

internal data class RegionalParentDestinationRequest(
    val zoneAnchorByChild: IntArray,
    val parentCellByAnchor: IntArray,
    val regionParentCells: List<Int>,
    val receiver: IntArray,
    val partition: RegionalPartitionResult,
    val region: RegionId,
    val parentToChild: IntArray,
    val terminals: Set<Int>,
    val outgoingTransfers: List<PhysicalBoundaryTransfer>,
    val portChildByTransferId: Map<String, Int>,
    val graph: EffectiveHydrologyGraphV1,
    val landMask: Array<BooleanArray>,
    val size: Int
)

/** Resolves the terminal reached by every route anchor from authoritative parent topology. */
internal object RegionalParentDestinationPreparation {
    fun prepare(request: RegionalParentDestinationRequest): LinkedHashMap<Int, Int> {
        val expectedTerminalByAnchor = linkedMapOf<Int, Int>()
        for (anchor in request.zoneAnchorByChild.distinct()) {
            val destination = destinationForAnchor(anchor, request) ?: continue
            expectedTerminalByAnchor[anchor] = destination
        }
        return expectedTerminalByAnchor
    }

    private fun destinationForAnchor(anchor: Int, request: RegionalParentDestinationRequest): Int? {
        val parentStart = request.parentCellByAnchor[anchor]
        if (parentStart !in request.receiver.indices) return null
        if (request.graph.floodedLakeByCell.containsKey(parentStart)) return request.parentToChild[parentStart]
        return traceParentDestination(parentStart, request)
    }

    private fun traceParentDestination(start: Int, request: RegionalParentDestinationRequest): Int? {
        var parent = start
        val seen = hashSetOf<Int>()
        while (parent in request.receiver.indices && seen.add(parent)) {
            val next = request.receiver[parent]
            val lakeDestination = request.graph.floodedLakeByCell[next]?.removePrefix("lake-node:")
            if (lakeDestination != null && request.partition.ownership.owner(next) == request.region)
                return request.parentToChild[next]
            if (isRegionalExit(parent, next, request)) return exitDestination(parent, request)
            parent = next
        }
        return null
    }

    private fun isRegionalExit(parent: Int, next: Int, request: RegionalParentDestinationRequest): Boolean =
        !request.landMask[parent / request.size][parent % request.size] || next !in request.receiver.indices ||
            request.partition.ownership.owner(next) != request.region ||
            !request.landMask[next / request.size][next % request.size]

    private fun exitDestination(parent: Int, request: RegionalParentDestinationRequest): Int? {
        val exit = request.outgoingTransfers.firstOrNull { it.fromCell == parent }
        return exit?.let { request.portChildByTransferId[it.id] }
            ?: request.parentToChild[parent].takeIf { it >= 0 && it in request.terminals }
    }

}
