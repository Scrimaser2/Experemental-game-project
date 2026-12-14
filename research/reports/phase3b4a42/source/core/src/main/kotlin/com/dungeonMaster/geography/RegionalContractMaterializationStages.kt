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

internal data class RegionalLakeContractMaterializationInput(
    val region: RegionId,
    val lakeIds: Set<String>,
    val graph: EffectiveHydrologyGraphV1,
    val physicalInventory: List<PhysicalCellInventory>,
    val ownership: RegionOwnership,
    val parentCells: List<Int>,
    val lakeDestinationByCell: List<String?>,
    val refinedLakeFootprints: Map<String, RegionalLakeFootprintFragment>,
    val transfers: List<PhysicalBoundaryTransfer>,
    val lakeTransfers: List<LakeAccountingTransfer>,
    val lakeRegionResidualsM3: Map<Pair<String, RegionId>, Double>
)

/** Builds regional fragments that refer to, but do not redefine, global logical lake contracts. */
internal object RegionalLakeContractMaterializer {
    fun materialize(input: RegionalLakeContractMaterializationInput): Map<String, RegionalLakeContract> = input.lakeIds.sorted().associateWith { lakeId ->
        val region = input.region
        val graph = input.graph
        val ownership = input.ownership
        val nodeId = "lake-node:$lakeId"
        val equilibrium = graph.lakeEquilibria.single { it.lakeNodeId == nodeId }
        val physicalItems = input.physicalInventory.filter { ownership.owner(it.cell) == region && it.lakeId == lakeId }
        val refinedFragment = input.refinedLakeFootprints[lakeId]
        val routeParents = input.parentCells.filter { input.lakeDestinationByCell.getOrNull(it) == lakeId }.toSet()
        val lakeEdges = graph.edges.filter { it.from == nodeId || it.to == nodeId }
        val outgoing = lakeEdges.filter { it.from == nodeId }
        val incoming = lakeEdges.filter { it.to == nodeId }
        val spill = graph.spillwayByLakeNode[nodeId]
        val lakeCellIds = refinedFragment?.physicalParentCells.orEmpty()
        val physicalCrossings = input.transfers.filter { transfer ->
            transfer.fromCell in lakeCellIds || transfer.toCell in lakeCellIds
        }
        val lakeAccounting = input.lakeTransfers.filter { it.lakeId == lakeId && (it.fromRegion == region || it.toRegion == region) }
        val imports = lakeAccounting.filter { it.toRegion == region }
        val relatedLakeIds = graph.lakeEquilibria.map { it.lakeNodeId }.toSet()
        val upstream = incoming.mapNotNull { edge -> edge.from.takeIf { it in relatedLakeIds }?.removePrefix("lake-node:") }.toSet()
        val downstream = outgoing.mapNotNull { edge -> edge.to.takeIf { it in relatedLakeIds }?.removePrefix("lake-node:") }.toSet()
        RegionalLakeContract(lakeId, equilibrium.surfaceElevationM,
            refinedFragment?.authoritativeParentFractions.orEmpty(),
            refinedFragment?.physicalParentCells.orEmpty(), physicalItems.map { it.cell }.toSet(), routeParents,
            refinedFragment?.parentCellOwnership.orEmpty(),
            physicalItems.sumOf { it.lakePrecipitationM3PerYear },
            physicalItems.sumOf { it.lakeLossesM3PerYear }, input.lakeRegionResidualsM3[lakeId to region] ?: 0.0,
            imports, lakeAccounting,
            physicalCrossings.filter { it.toCell in lakeCellIds },
            physicalCrossings.filter { it.fromCell in lakeCellIds }, incoming, outgoing, spill,
            spill?.second,
            nodeId in graph.terminals, upstream, downstream)
    }
}

private data class RegionalPartitionLakeData(
    val lakeDestinationByCell: List<String?>,
    val refinedLakeFootprints: Map<String, RegionalLakeFootprintFragment>,
    val lakeIds: Set<String>,
    val levels: Map<String, Double>
)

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
        val effectiveRiverTransferIds = effectiveRiverTransfers(transfers, graph, riverThresholdM3PerYear)
        val parentCells = ownership.byCell.indices.filter { ownership.owner(it) == region }
        val lakeData = prepareLakeData(ownership, region, parentCells, graph, physicalInventory)
        val parentCellSet = parentCells.toHashSet()
        val internalTopology = graph.routingReceivers.indices.asSequence().filter { it in parentCellSet && graph.routingReceivers[it] in parentCellSet }
            .associateWith { graph.routingReceivers[it] }
        val destinations = graph.routingReceivers.indices.asSequence().filter { it in parentCellSet }
            .associateWith { graph.routingReceivers[it] }
        val terms = RegionalContractPhysicalTerms.materialize(physicalInventory, ownership, region)
        val lakeContracts = RegionalLakeContractMaterializer.materialize(
            RegionalLakeContractMaterializationInput(
                region, lakeData.lakeIds, graph, physicalInventory, ownership, parentCells,
                lakeData.lakeDestinationByCell, lakeData.refinedLakeFootprints, transfers,
                partition.lakeTransfers, partition.lakeRegionResidualsM3
            )
        )
        val lakeDestinations = parentCells.mapNotNull { cell ->
            lakeData.lakeDestinationByCell.getOrNull(cell)?.let { cell to it }
        }.toMap()
        return materializeContract(RegionalPartitionContractParts(
            partition, region, graph, ownership, ledger, transfers, effectiveRiverTransferIds, parentCells,
            lakeData, internalTopology, destinations, terms, lakeContracts, lakeDestinations,
            originalParentElevationM, conditionedParentElevationM
        ))
    }

    private fun effectiveRiverTransfers(
        transfers: List<PhysicalBoundaryTransfer>,
        graph: EffectiveHydrologyGraphV1,
        riverThresholdM3PerYear: Double
    ): Set<String> = transfers.filter { transfer ->
        graph.edges.any { edge -> edge.annualVolumeM3 >= riverThresholdM3PerYear &&
            edge.type in setOf("RASTER_D8", "INTERNAL_DEPRESSION_DRAINAGE", "OCEAN_DISCHARGE", "WORLD_BOUNDARY_DISCHARGE") &&
            edge.parentRasterPath.zipWithNext().any { it.first == transfer.fromCell && it.second == transfer.toCell }
        }
    }.map { it.id }.toSet()

    private fun prepareLakeData(
        ownership: RegionOwnership,
        region: RegionId,
        parentCells: List<Int>,
        graph: EffectiveHydrologyGraphV1,
        physicalInventory: List<PhysicalCellInventory>
    ): RegionalPartitionLakeData {
        val lakeDestinationByCell = ParentRouteLakeDestinationResolver.resolveAll(
            graph.routingReceivers.toIntArray(), graph.floodedLakeByCell
        )
        val bounds = ownership.bounds.single { it.id == region }
        val parentSpacing = 350_000.0 / (ownership.rasterSize - 1)
        val footprintInputs = physicalInventory.asSequence().filter { item ->
            item.lakeId != null && item.floodedFraction > 0.0 && item.physicalAreaM2 > 0.0
        }.mapNotNull { item ->
            parentLakeFraction(item, ownership, bounds, parentSpacing)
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
        return RegionalPartitionLakeData(lakeDestinationByCell, refinedLakeFootprints, lakeIds, levels)
    }

    private fun parentLakeFraction(
        item: PhysicalCellInventory,
        ownership: RegionOwnership,
        bounds: OwnedRegionBounds,
        parentSpacing: Double
    ): AuthoritativeLakeParentFraction? {
        val side = kotlin.math.sqrt(item.physicalAreaM2)
        val x = item.cell % ownership.rasterSize * parentSpacing
        val y = item.cell / ownership.rasterSize * parentSpacing
        if (x + side / 2.0 <= bounds.minX || x - side / 2.0 >= bounds.maxX ||
            y + side / 2.0 <= bounds.minY || y - side / 2.0 >= bounds.maxY) return null
        return AuthoritativeLakeParentFraction(item.lakeId!!, item.cell, item.floodedFraction,
            item.physicalAreaM2, x, y, ownership.owner(item.cell))
    }

    private fun materializeContract(parts: RegionalPartitionContractParts): RegionalHydrologyContract {
        val selectedOriginal = selectedElevations(parts.originalParentElevationM, parts.parentCells, parts.ownership)
        val selectedConditioned = selectedElevations(parts.conditionedParentElevationM, parts.parentCells, parts.ownership)
        return RegionalHydrologyContract(parts.region,
            Collections.unmodifiableList(ArrayList(parts.transfers)),
            Collections.unmodifiableList(ArrayList(parts.transfers.filter { it.id in parts.effectiveRiverTransferIds })),
            parts.ledger.localPrecipitationM3, Collections.unmodifiableSet(LinkedHashSet(parts.lakeData.lakeIds)),
            Collections.unmodifiableMap(LinkedHashMap(parts.lakeData.levels)),
            Collections.unmodifiableList(ArrayList(parts.partition.lakeTransfers.filter {
                it.fromRegion == parts.region || it.toRegion == parts.region
            })),
            parts.partition.seed, "l0-conservative-v1", EffectiveHydrologyGraphIdentity.compute(parts.graph),
            Collections.unmodifiableList(ArrayList(parts.parentCells)),
            Collections.unmodifiableMap(parts.parentCells.associateWith { parts.region }),
            Collections.unmodifiableMap(LinkedHashMap(selectedOriginal)),
            Collections.unmodifiableMap(LinkedHashMap(selectedConditioned)),
            Collections.unmodifiableMap(LinkedHashMap(parts.internalTopology)),
            Collections.unmodifiableMap(LinkedHashMap(parts.destinations)),
            Collections.unmodifiableList(ArrayList(parts.terms)),
            Collections.unmodifiableMap(parts.graph.spillwayByLakeNode.filterKeys {
                it.removePrefix("lake-node:") in parts.lakeData.lakeIds
            }),
            parts.terms.sumOf { it.netRunoffM3PerYear },
            Collections.unmodifiableMap(LinkedHashMap(parts.lakeContracts)),
            Collections.unmodifiableMap(LinkedHashMap(parts.lakeDestinations)),
            Collections.unmodifiableMap(LinkedHashMap(parts.lakeData.refinedLakeFootprints)))
    }

    private fun selectedElevations(values: DoubleArray, parentCells: List<Int>, ownership: RegionOwnership): Map<Int, Double> =
        if (values.size == ownership.byCell.size) parentCells.associateWith { values[it] } else emptyMap()
}

private data class RegionalPartitionContractParts(
    val partition: RegionalPartitionResult,
    val region: RegionId,
    val graph: EffectiveHydrologyGraphV1,
    val ownership: RegionOwnership,
    val ledger: RegionalWaterLedger,
    val transfers: List<PhysicalBoundaryTransfer>,
    val effectiveRiverTransferIds: Set<String>,
    val parentCells: List<Int>,
    val lakeData: RegionalPartitionLakeData,
    val internalTopology: Map<Int, Int>,
    val destinations: Map<Int, Int>,
    val terms: List<RegionalCellPhysicalTerms>,
    val lakeContracts: Map<String, RegionalLakeContract>,
    val lakeDestinations: Map<Int, String>,
    val originalParentElevationM: DoubleArray,
    val conditionedParentElevationM: DoubleArray
)
