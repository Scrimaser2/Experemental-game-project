package com.dungeonMaster.geography

import java.util.Collections

/** Materializes regional physical terms from the already authoritative global inventory. */
internal object RegionalContractPhysicalTerms {
    fun materialize(
        physicalInventory: List<PhysicalCellInventory>,
        ownership: RegionOwnership,
        region: RegionId
    ): List<RegionalCellPhysicalTerms> = physicalInventory.filter { ownership.owner(it.cell) == region }.map { item ->
        val split = PhysicalWaterTermSplitter.split(item)
        RegionalCellPhysicalTerms(item.cell, item.precipitationM3PerYear, item.lossesM3PerYear,
            split.landNetRunoffM3PerYear, item.floodedFraction, item.lakeId,
            split.landPrecipitationM3PerYear, split.landLossesM3PerYear,
            split.lakePrecipitationM3PerYear, split.lakeLossesM3PerYear)
    }
}

/** Builds regional fragments that refer to, but do not redefine, global logical lake contracts. */
internal object RegionalLakeContractMaterializer {
    fun materialize(
        region: RegionId,
        lakeIds: Set<String>,
        graph: EffectiveHydrologyGraphV1,
        physicalInventory: List<PhysicalCellInventory>,
        ownership: RegionOwnership,
        parentCells: List<Int>,
        lakeDestinationByCell: List<String?>,
        refinedLakeFootprints: Map<String, RegionalLakeFootprintFragment>,
        transfers: List<PhysicalBoundaryTransfer>,
        lakeTransfers: List<LakeAccountingTransfer>,
        lakeRegionResidualsM3: Map<Pair<String, RegionId>, Double>
    ): Map<String, RegionalLakeContract> = lakeIds.sorted().associateWith { lakeId ->
        val nodeId = "lake-node:$lakeId"
        val equilibrium = graph.lakeEquilibria.single { it.lakeNodeId == nodeId }
        val physicalItems = physicalInventory.filter { ownership.owner(it.cell) == region && it.lakeId == lakeId }
        val refinedFragment = refinedLakeFootprints[lakeId]
        val routeParents = parentCells.filter { lakeDestinationByCell.getOrNull(it) == lakeId }.toSet()
        val lakeEdges = graph.edges.filter { it.from == nodeId || it.to == nodeId }
        val outgoing = lakeEdges.filter { it.from == nodeId }
        val incoming = lakeEdges.filter { it.to == nodeId }
        val spill = graph.spillwayByLakeNode[nodeId]
        val lakeCellIds = refinedFragment?.physicalParentCells.orEmpty()
        val physicalCrossings = transfers.filter { transfer ->
            transfer.fromCell in lakeCellIds || transfer.toCell in lakeCellIds
        }
        val lakeAccounting = lakeTransfers.filter { it.lakeId == lakeId && (it.fromRegion == region || it.toRegion == region) }
        val imports = lakeAccounting.filter { it.toRegion == region }
        val relatedLakeIds = graph.lakeEquilibria.map { it.lakeNodeId }.toSet()
        val upstream = incoming.mapNotNull { edge -> edge.from.takeIf { it in relatedLakeIds }?.removePrefix("lake-node:") }.toSet()
        val downstream = outgoing.mapNotNull { edge -> edge.to.takeIf { it in relatedLakeIds }?.removePrefix("lake-node:") }.toSet()
        RegionalLakeContract(lakeId, equilibrium.surfaceElevationM,
            refinedFragment?.authoritativeParentFractions.orEmpty(),
            refinedFragment?.physicalParentCells.orEmpty(), physicalItems.map { it.cell }.toSet(), routeParents,
            refinedFragment?.parentCellOwnership.orEmpty(),
            physicalItems.sumOf { it.lakePrecipitationM3PerYear },
            physicalItems.sumOf { it.lakeLossesM3PerYear }, lakeRegionResidualsM3[lakeId to region] ?: 0.0,
            imports, lakeAccounting,
            physicalCrossings.filter { it.toCell in lakeCellIds },
            physicalCrossings.filter { it.fromCell in lakeCellIds }, incoming, outgoing, spill,
            spill?.second,
            nodeId in graph.terminals, upstream, downstream)
    }
}

/** Publishes a region's authoritative contract from one completed global partition. */
internal object RegionalPartitionContractMaterializer {
    fun materialize(
        partition: RegionalPartitionResult,
        region: RegionId,
        graph: EffectiveHydrologyGraphV1,
        originalParentElevationM: DoubleArray,
        conditionedParentElevationM: DoubleArray,
        physicalInventory: List<PhysicalCellInventory>,
        riverThresholdM3PerYear: Double
    ): RegionalHydrologyContract {
        val ownership = partition.ownership
        val ledger = partition.ledgers.single { it.region == region }
        val transfers = partition.physicalTransfers.filter { it.fromRegion == region || it.toRegion == region }
        val effectiveRiverTransferIds = transfers.filter { transfer ->
            graph.edges.any { edge -> edge.annualVolumeM3 >= riverThresholdM3PerYear &&
                edge.type in setOf("RASTER_D8", "INTERNAL_DEPRESSION_DRAINAGE", "OCEAN_DISCHARGE", "WORLD_BOUNDARY_DISCHARGE") &&
                edge.parentRasterPath.zipWithNext().any { it.first == transfer.fromCell && it.second == transfer.toCell }
            }
        }.map { it.id }.toSet()
        val parentCells = ownership.byCell.indices.filter { ownership.owner(it) == region }
        val lakeDestinationByCell = ParentRouteLakeDestinationResolver.resolveAll(graph.routingReceivers.toIntArray(), graph.floodedLakeByCell)
        val bounds = ownership.bounds.single { it.id == region }
        val parentSpacing = 350_000.0 / (ownership.rasterSize - 1)
        val footprintInputs = physicalInventory.asSequence().filter { item ->
            item.lakeId != null && item.floodedFraction > 0.0 && item.physicalAreaM2 > 0.0
        }.mapNotNull { item ->
            val side = kotlin.math.sqrt(item.physicalAreaM2)
            val x = item.cell % ownership.rasterSize * parentSpacing
            val y = item.cell / ownership.rasterSize * parentSpacing
            if (x + side / 2.0 <= bounds.minX || x - side / 2.0 >= bounds.maxX ||
                y + side / 2.0 <= bounds.minY || y - side / 2.0 >= bounds.maxY) null
            else AuthoritativeLakeParentFraction(item.lakeId!!, item.cell, item.floodedFraction,
                item.physicalAreaM2, x, y, ownership.owner(item.cell))
        }.toList()
        val footprintWidth = kotlin.math.floor((bounds.maxX - bounds.minX) / 250.0).toInt()
        val footprintHeight = kotlin.math.floor((bounds.maxY - bounds.minY) / 250.0).toInt()
        val refinedLakeFootprints = if (footprintWidth <= 0 || footprintHeight <= 0) emptyMap() else
            RegionalLakeFootprintRefiner.refine(footprintInputs, bounds, footprintWidth, footprintHeight, 250)
        val lakeIds = parentCells.asSequence().mapNotNull { cell ->
            (graph.floodedLakeByCell[cell] ?: graph.lakeOwnershipByCell[cell])?.removePrefix("lake-node:")
                ?: lakeDestinationByCell.getOrNull(cell)
        }.toSet() + refinedLakeFootprints.keys
        val levels = graph.lakeEquilibria.filter { it.lakeNodeId.removePrefix("lake-node:") in lakeIds }
            .associate { it.lakeNodeId.removePrefix("lake-node:") to it.surfaceElevationM }
        val parentCellSet = parentCells.toHashSet()
        val internalTopology = graph.routingReceivers.indices.asSequence().filter { it in parentCellSet && graph.routingReceivers[it] in parentCellSet }
            .associateWith { graph.routingReceivers[it] }
        val destinations = graph.routingReceivers.indices.asSequence().filter { it in parentCellSet }
            .associateWith { graph.routingReceivers[it] }
        val terms = RegionalContractPhysicalTerms.materialize(physicalInventory, ownership, region)
        val lakeContracts = RegionalLakeContractMaterializer.materialize(
            region, lakeIds, graph, physicalInventory, ownership, parentCells, lakeDestinationByCell,
            refinedLakeFootprints, transfers, partition.lakeTransfers, partition.lakeRegionResidualsM3
        )
        val lakeDestinations = parentCells.mapNotNull { cell ->
            lakeDestinationByCell.getOrNull(cell)?.let { cell to it }
        }.toMap()
        fun selected(values: DoubleArray): Map<Int, Double> = if (values.size == ownership.byCell.size)
            parentCells.associateWith { values[it] } else emptyMap()
        return RegionalHydrologyContract(region,
            Collections.unmodifiableList(ArrayList(transfers)),
            Collections.unmodifiableList(ArrayList(transfers.filter { it.id in effectiveRiverTransferIds })),
            ledger.localPrecipitationM3, Collections.unmodifiableSet(LinkedHashSet(lakeIds)),
            Collections.unmodifiableMap(LinkedHashMap(levels)),
            Collections.unmodifiableList(ArrayList(partition.lakeTransfers.filter { it.fromRegion == region || it.toRegion == region })),
            partition.seed, "l0-conservative-v1", EffectiveHydrologyGraphIdentity.compute(graph),
            Collections.unmodifiableList(ArrayList(parentCells)),
            Collections.unmodifiableMap(parentCells.associateWith { region }),
            Collections.unmodifiableMap(LinkedHashMap(selected(originalParentElevationM))),
            Collections.unmodifiableMap(LinkedHashMap(selected(conditionedParentElevationM))),
            Collections.unmodifiableMap(LinkedHashMap(internalTopology)),
            Collections.unmodifiableMap(LinkedHashMap(destinations)),
            Collections.unmodifiableList(ArrayList(terms)),
            Collections.unmodifiableMap(graph.spillwayByLakeNode.filterKeys { it.removePrefix("lake-node:") in lakeIds }),
            terms.sumOf { it.netRunoffM3PerYear },
            Collections.unmodifiableMap(LinkedHashMap(lakeContracts)),
            Collections.unmodifiableMap(LinkedHashMap(lakeDestinations)),
            Collections.unmodifiableMap(LinkedHashMap(refinedLakeFootprints)))
    }
}
