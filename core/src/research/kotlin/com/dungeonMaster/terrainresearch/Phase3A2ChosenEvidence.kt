package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

/** Per-chosen-region evidence: generates once, then appends each artifact family in baseline order. */
internal class ChosenRegionEvidence(
    val replay: Phase3A2SeedReplay,
    val chosen: OwnedRegionBounds,
    val sharedConstraints: Map<String, Double>
) {
    val seed = replay.seed
    val outputs = replay.outputs
    val world = replay.world
    val graph = replay.graph
    val partition = replay.partition
    val inventory = replay.inventory
    val regionalConfig = replay.regionalConfig
    val regionSizeM = replay.regionSizeM
    val cellSizeM = replay.cellSizeM

    lateinit var result: RegionalTerrainResult
    lateinit var contract: RegionalHydrologyContract
    var elapsed = 0.0
    var runoff = 0.0
    var residual = 0.0
    lateinit var riverMetrics: Map<Double, RegionalRiverMetrics>

    fun run() {
        val started = System.nanoTime()
        result = RegionalTerrainGenerator.generate(
            RegionalTerrainGenerationRequest(world, chosen, regionSizeM, cellSizeM, graph, partition, inventory, regionalConfig, sharedConstraints)
        )
        elapsed = (System.nanoTime() - started) / 1e6
        contract = partition.contract(
            chosen.id, graph,
            DoubleArray(world.size * world.size) { i -> world.fields.height[i / world.size][i % world.size] * 3500.0 },
            world.hydrology.filledHeight.map { it.toDouble() * 3500.0 }.toDoubleArray(), inventory
        )
        runoff = result.localNetRunoffM3PerYear.sum()
        residual = result.drainage.regionalResidualM3PerYear
        appendSpatialPortLedger()
        appendWaterLedger()
        appendPorts()
        appendIncomingGroups()
        appendTransitAudit()
        appendOutletSources()
        appendRiverConnectivity()
        appendConditioning()
        appendConditioningPath()
        appendDeterminismAndPerformance()
        appendFailure()
        appendReport()
        renderDiagnostics()
        stitchAdjacent()
    }
}
