package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionalTerrainConfig
import com.dungeonMaster.geography.RegionalTerrainResult
import com.dungeonMaster.generation.HydrologyConfig
import java.security.MessageDigest

/** Canonical subsystem hashes for explaining a full-state mismatch. Floating values use raw IEEE bits. */
internal object ReplayComponentHashes {
    fun hashResultComponents(
        result: RegionalTerrainResult,
        seed: Long,
        hydrologyConfig: HydrologyConfig,
        config: RegionalTerrainConfig
    ): Map<String, String> {
        val runConfig = listOf(
            seed, result.cellSizeM, result.width, result.height,
            hydrologyConfig.cellSizeMeters.toBits(), hydrologyConfig.elevationRangeMeters.toBits(),
            hydrologyConfig.depressionMinDepthMeters.toBits(), hydrologyConfig.minimumLakeAreaCells,
            hydrologyConfig.minimumLakeDepthMeters.toBits(), hydrologyConfig.lakeInfiltrationMmPerYear.toBits(),
            hydrologyConfig.minimumRiverDischargeM3PerYear.toBits(), hydrologyConfig.maximumRiverSources,
            config.detail2KmPeakAmplitudeM.toBits(), config.detail1KmPeakAmplitudeM.toBits(),
            config.maxConditioningM.toBits(), config.riverThresholdM3PerYear.toBits()
        ).joinToString("|")
        return sortedMapOf(
            "run_identity" to runIdentityComponent(result, seed, runConfig),
            "terrain_and_sources" to terrainAndSourcesComponent(result),
            "drainage_and_destinations" to drainageAndDestinationsComponent(result),
            "physical_ports_and_connectors" to ReplayNetworkComponentHashes.physicalPortsAndConnectorsComponent(result),
            "adaptive_refinement" to ReplayNetworkComponentHashes.adaptiveRefinementComponent(result),
            "lake_network_and_transfers" to ReplayNetworkComponentHashes.lakeNetworkComponent(result),
            "lake_geometry_and_bathymetry" to ReplayNetworkComponentHashes.lakeGeometryComponent(result)
        )
    }

    internal fun component(name: String, records: ((String) -> Unit) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val emit: (String) -> Unit = { record ->
            digest.update(record.toByteArray(Charsets.UTF_8)); digest.update('\n'.code.toByte())
        }
        emit("component=$name;schema=regional-state-v1")
        records(emit)
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun bits(value: Double) = value.toBits().toString(16)

    internal fun array(name: String, values: DoubleArray, emit: (String) -> Unit) {
        emit("array=$name;size=${values.size}")
        values.forEachIndexed { index, value -> emit("$name|$index|${bits(value)}") }
    }

    internal fun intArray(name: String, values: IntArray, emit: (String) -> Unit) {
        emit("int-array=$name;size=${values.size}")
        values.forEachIndexed { index, value -> emit("$name|$index|$value") }
    }

    private fun runIdentityComponent(result: RegionalTerrainResult, seed: Long, runConfig: String): String =
        component("run_identity") { emit ->
            emit(
                "seed=$seed|config=$runConfig|region=${result.region}|bounds=" +
                    listOf(result.bounds.minX, result.bounds.minY, result.bounds.maxX, result.bounds.maxY)
                        .joinToString(",") { bits(it) }
            )
            emit("status=${result.status}|graph=${result.graphIdentity}")
        }

    private fun terrainAndSourcesComponent(result: RegionalTerrainResult): String =
        component("terrain_and_sources") { emit ->
            emit("boundary_volume_discrepancy=${bits(result.boundaryVolumeDiscrepancyM3PerYear)}")
            emit("mandatory_connection_count=${result.mandatoryConnectionCount}")
            array("parent_elevation", result.parentElevationM, emit)
            array("original_elevation", result.originalElevationM, emit)
            array("conditioned_elevation", result.conditionedElevationM, emit)
            array("precipitation", result.precipitationM3PerYear, emit)
            array("losses", result.lossesM3PerYear, emit)
            array("local_runoff", result.localNetRunoffM3PerYear, emit)
            result.physicalSourceParentsByChild.toSortedMap().forEach { (child, parents) ->
                emit("source_parents|$child|${parents.sorted().joinToString(",")}")
            }
            result.resolvedWaterLedger?.let { ledger ->
                emit(
                    "water_ledger|" + listOf(
                        ledger.landPrecipitationM3PerYear, ledger.lakePrecipitationM3PerYear,
                        ledger.landLossesM3PerYear, ledger.lakeLossesM3PerYear,
                        ledger.physicalBoundaryInflowM3PerYear, ledger.transitInflowM3PerYear,
                        ledger.lakeSpillwayInflowM3PerYear, ledger.lakeAccountingInflowM3PerYear,
                        ledger.physicalBoundaryOutflowM3PerYear, ledger.transitOutflowM3PerYear,
                        ledger.lakeAccountingOutflowM3PerYear, ledger.terminalDischargeM3PerYear,
                        ledger.residualM3PerYear
                    ).joinToString("|") { bits(it) }
                )
            }
        }

    private fun drainageAndDestinationsComponent(result: RegionalTerrainResult): String =
        component("drainage_and_destinations") { emit ->
            emit(
                "drainage_status=${result.drainage.status}|conditioning_mode=${result.drainage.conditioningMode}|" +
                    "max_conditioning=${bits(result.drainage.maximumConditioningM)}|" +
                    "fill=${bits(result.drainage.fillMaximumConditioningM)}|" +
                    "breach=${bits(result.drainage.breachMaximumConditioningM)}|" +
                    "regional_residual=${bits(result.drainage.regionalResidualM3PerYear)}"
            )
            intArray("downstream", result.drainage.downstream, emit)
            array("accumulation", result.drainage.accumulationM3PerYear, emit)
            array("node_residual", result.drainage.nodeResidualM3PerYear, emit)
            result.drainage.terminalCells.sorted().forEach { emit("terminal|$it") }
            result.drainage.riverCells.sorted().forEach { emit("river|$it") }
            result.inheritedRiverCells.sorted().forEach { emit("inherited_river|$it") }
            result.transitPathCells.sorted().forEach { emit("transit_path|$it") }
            result.routingAnchorByChild?.let { intArray("routing_anchor", it, emit) }
            result.expectedTerminalByChild?.let { intArray("expected_terminal", it, emit) }
            result.mandatoryDownstream.toSortedMap().forEach { (from, to) -> emit("mandatory|$from|$to") }
            result.parentCellToChild.toSortedMap().forEach { (parent, child) -> emit("parent_child|$parent|$child") }
            result.authoritativeDestinationByAnchor.toSortedMap().forEach { (anchor, child) ->
                emit("authority_destination|$anchor|$child")
            }
            result.logicalDestinationByAnchor.toSortedMap().forEach { (anchor, destination) ->
                emit("logical_destination|$anchor|$destination")
            }
        }
}
