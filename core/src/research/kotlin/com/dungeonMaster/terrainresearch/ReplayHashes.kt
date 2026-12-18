package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionalHydrologyContract
import com.dungeonMaster.geography.RegionalTerrainConfig
import com.dungeonMaster.geography.RegionalTerrainResult
import com.dungeonMaster.generation.HydrologyConfig
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Ordered SHA-256 record writer. Every helper appends bytes in exactly the order the
 * original Replay digest code used, so the resulting fingerprints remain comparable.
 */
internal class ReplayDigestWriter {
    private val digest = MessageDigest.getInstance("SHA-256")

    fun text(value: String): ReplayDigestWriter = apply { digest.update(value.toByteArray()) }

    fun int(value: Int): ReplayDigestWriter =
        apply { digest.update(ByteBuffer.allocate(4).putInt(value).array()) }

    fun longBits(value: Long): ReplayDigestWriter =
        apply { digest.update(ByteBuffer.allocate(8).putLong(value).array()) }

    fun doubleBits(value: Double): ReplayDigestWriter = longBits(value.toBits())

    fun doubles(values: DoubleArray): ReplayDigestWriter = apply { values.forEach { doubleBits(it) } }

    fun hex(): String = digest.digest().joinToString("") { "%02x".format(it) }
}

/**
 * Whole-state, component, composite and contract digests for a regional terrain result.
 *
 * These are compatibility interfaces: record order, field encoding, raw IEEE bit conversion and
 * sorted-map traversal are part of the contract and must not be normalized or reordered.
 */
internal object ReplayHashes {
    fun hashResult(result: RegionalTerrainResult): String {
        val writer = ReplayDigestWriter()
        writeResultHeaderAndTerrain(writer, result)
        writeResultSourcesAndDrainage(writer, result)
        writeResultDestinationsAndLakeInflow(writer, result)
        writeResultWaterLedger(writer, result)
        writeResultPortsAndConnectors(writer, result)
        writeResultLakeOutflowsAndFootprints(writer, result)
        writeResultAdaptiveRefinement(writer, result)
        writeResultLakeGraph(writer, result)
        writeResultLakeShorelines(writer, result)
        return writer.hex()
    }

    private fun writeResultHeaderAndTerrain(writer: ReplayDigestWriter, result: RegionalTerrainResult) {
        writer.text(
            "HDR|${result.region}|${result.bounds.minX.toBits()}|${result.bounds.minY.toBits()}|" +
                "${result.bounds.maxX.toBits()}|${result.bounds.maxY.toBits()}|${result.cellSizeM}|" +
                "${result.width}|${result.height}|${result.status}|${result.graphIdentity}\n"
        )
        result.drainage.downstream.forEach { writer.int(it) }
        writer.doubles(result.parentElevationM).doubles(result.originalElevationM)
        writer.doubles(result.precipitationM3PerYear).doubles(result.lossesM3PerYear)
            .doubles(result.localNetRunoffM3PerYear)
    }

    private fun writeResultSourcesAndDrainage(writer: ReplayDigestWriter, result: RegionalTerrainResult) {
        result.physicalSourceParentsByChild.toSortedMap().forEach { (cell, parents) ->
            writer.text("S|$cell|${parents.sorted().joinToString(",")}\n")
        }
        writer.doubles(result.conditionedElevationM).doubles(result.drainage.accumulationM3PerYear)
        result.drainage.nodeResidualM3PerYear.forEach { writer.longBits(it.toBits()) }
        result.actualBoundaryFlowByPort.toSortedMap().forEach { (id, flow) ->
            writer.text("FA|$id|${flow.toBits()}\n")
        }
        result.expectedBoundaryFlowByPort.toSortedMap().forEach { (id, flow) ->
            writer.text("FE|$id|${flow.toBits()}\n")
        }
        result.drainage.terminalCells.sorted().forEach { writer.text("T|$it\n") }
        result.drainage.riverCells.sorted().forEach { writer.text("V|$it\n") }
        result.inheritedRiverCells.sorted().forEach { writer.text("IR|$it\n") }
    }

    private fun writeResultDestinationsAndLakeInflow(writer: ReplayDigestWriter, result: RegionalTerrainResult) {
        result.routingAnchorByChild?.forEachIndexed { cell, anchor -> writer.text("RA|$cell|$anchor\n") }
        result.expectedTerminalByChild?.forEachIndexed { cell, terminal -> writer.text("ET|$cell|$terminal\n") }
        result.mandatoryDownstream.toSortedMap().forEach { (cell, target) ->
            writer.text("MD|$cell|$target\n")
        }
        result.parentCellToChild.toSortedMap().forEach { (parent, child) ->
            writer.text("PC|$parent|$child\n")
        }
        result.importedBoundaryFlowByChild.toSortedMap().forEach { (cell, flow) ->
            writer.text("IC|$cell|${flow.toBits()}\n")
        }
        result.importedBoundaryFlowByTransfer.toSortedMap().forEach { (id, flow) ->
            writer.text("IT|$id|${flow.toBits()}\n")
        }
        result.lakeInflowByTerminalCellM3PerYear.toSortedMap().forEach { (cell, flow) ->
            writer.text("LI|$cell|${flow.toBits()}\n")
        }
        result.lakeInflowByLakeM3PerYear.toSortedMap().forEach { (lake, flow) ->
            writer.text("LIL|$lake|${flow.toBits()}\n")
        }
    }

    private fun writeResultWaterLedger(writer: ReplayDigestWriter, result: RegionalTerrainResult) {
        result.resolvedWaterLedger?.let { ledger ->
            writer.text(
                "WL|${ledger.landPrecipitationM3PerYear.toBits()}|${ledger.lakePrecipitationM3PerYear.toBits()}|" +
                    "${ledger.landLossesM3PerYear.toBits()}|${ledger.lakeLossesM3PerYear.toBits()}|" +
                    "${ledger.physicalBoundaryInflowM3PerYear.toBits()}|${ledger.transitInflowM3PerYear.toBits()}|" +
                    "${ledger.lakeSpillwayInflowM3PerYear.toBits()}|${ledger.lakeAccountingInflowM3PerYear.toBits()}|" +
                    "${ledger.physicalBoundaryOutflowM3PerYear.toBits()}|${ledger.transitOutflowM3PerYear.toBits()}|" +
                    "${ledger.lakeAccountingOutflowM3PerYear.toBits()}|${ledger.terminalDischargeM3PerYear.toBits()}|" +
                    "${ledger.residualM3PerYear.toBits()}\n"
            )
        }
    }

    private fun writeResultPortsAndConnectors(writer: ReplayDigestWriter, result: RegionalTerrainResult) {
        result.physicalBoundaryPorts.sortedWith(compareBy({ it.crossingId }, { it.direction })).forEach { p ->
            writer.text(
                "P|${p.transferId}|${p.crossingId}|${p.crossingSequenceIndex}|${p.crossingX_M.toBits()}|" +
                    "${p.crossingY_M.toBits()}|${p.direction}|${p.annualVolumeM3PerYear.toBits()}|${p.fromCell}|" +
                    "${p.toCell}|${p.adjacentChildCell}|${p.drainageDestinationChildCell}|" +
                    "${p.routingEntryChildCell}|${p.adaptiveConnectorPath.joinToString(";")}\n"
            )
        }
        result.transitPathCells.sorted().forEach { writer.text("TP|$it\n") }
        result.typedAdaptiveConnectorRoutes.sortedBy { it.crossingId }.forEach { route ->
            writer.text(
                "AC|${route.crossingId}|${route.terminalChildCell}|${route.volumeM3PerYear.toBits()}|" +
                    "${route.crossingConditionedElevationM.toBits()}\n"
            )
            route.vertices.forEach { v ->
                writer.text(
                    "AV|${v.id}|${v.xM.toBits()}|${v.yM.toBits()}|${v.originalElevationM.toBits()}|" +
                        "${v.conditionedElevationM.toBits()}\n"
                )
            }
        }
        result.sharedBoundaryElevationByCrossing.toSortedMap().forEach { (id, elevation) ->
            writer.text("SH|$id|${elevation.toBits()}\n")
        }
        result.logicalDestinationByAnchor.toSortedMap().forEach { (anchor, destination) ->
            writer.text("LD|$anchor|$destination\n")
        }
    }

    private fun writeResultLakeOutflowsAndFootprints(writer: ReplayDigestWriter, result: RegionalTerrainResult) {
        result.lakeSpillwayOutflowM3PerYear.toSortedMap().forEach { (lakeId, volume) ->
            writer.text(
                "LO|$lakeId|${volume.toBits()}|${result.lakeSpillwayOutletChildByLake[lakeId]}|" +
                    "${result.lakeSpillwayOutletNodeByLake[lakeId]}\n"
            )
        }
        result.refinedLakeFootprints.toSortedMap().forEach { (lakeId, footprint) ->
            writer.text(
                "LF|$lakeId|${footprint.authoritativeFloodedAreaM2.toBits()}|" +
                    "${footprint.refinedFloodedAreaM2.toBits()}|${footprint.connectedComponents}|" +
                    "${footprint.geometryValid}\n"
            )
            footprint.floodedCoverageByL1Cell.toSortedMap().forEach { (cell, fraction) ->
                writer.text("LFC|$lakeId|$cell|${fraction.toBits()}\n")
            }
            footprint.authoritativeParentFractions.toSortedMap().forEach { (cell, fraction) ->
                writer.text("LFP|$lakeId|$cell|${fraction.toBits()}|${footprint.parentCellOwnership[cell]}\n")
            }
        }
    }

    private fun writeResultAdaptiveRefinement(writer: ReplayDigestWriter, result: RegionalTerrainResult) {
        result.adaptiveRefinementPatches.sortedBy { it.coarseCell }.forEach { patch ->
            writer.text("RP|${patch.coarseCell}|${patch.level}\n")
            patch.nodes.sortedBy { it.id }.forEach { node ->
                writer.text(
                    "RN|${node.id}|${node.xM.toBits()}|${node.yM.toBits()}|${node.cellSizeM.toBits()}|" +
                        "${node.elevationM.toBits()}|${node.conditionedElevationM.toBits()}|" +
                        "${node.precipitationM3PerYear.toBits()}|${node.lossesM3PerYear.toBits()}|" +
                        "${node.runoffM3PerYear.toBits()}\n"
                )
                node.sourceContributions.sortedWith(compareBy({ it.parentCell }, { it.destinationId }))
                    .forEach { contribution ->
                        writer.text(
                            "RSC|${contribution.parentCell}|${contribution.destinationId}|" +
                                "${contribution.runoffM3PerYear.toBits()}\n"
                        )
                    }
            }
            patch.connectors.sortedBy { it.crossingId }.forEach { connector ->
                writer.text(
                    "RC|${connector.crossingId}|${connector.nodeId}|${connector.xM.toBits()}|" +
                        "${connector.yM.toBits()}|${connector.volumeM3PerYear.toBits()}|${connector.source}|" +
                        "${connector.destination}\n"
                )
            }
        }
        result.adaptiveFlowPaths.sortedBy { it.flowId }.forEach { path ->
            writer.text(
                "RF|${path.flowId}|${path.destinationId}|${path.volumeM3PerYear.toBits()}|" +
                    "${path.importedTransit}|${path.coarseTransitionChildCell}|" +
                    "${path.path.joinToString(";")}|${path.coarseContinuationChildCells.joinToString(";")}\n"
            )
        }
    }

    private fun writeResultLakeGraph(writer: ReplayDigestWriter, result: RegionalTerrainResult) {
        result.regionalLakeGraph?.let { lakeGraph ->
            lakeGraph.nodes.sorted().forEach { writer.text("LGN|$it\n") }
            lakeGraph.edges.sortedBy { it.id }.forEach { edge ->
                writer.text(
                    "LGE|${edge.id}|${edge.fromNode}|${edge.toNode}|${edge.kind}|" +
                        "${edge.annualVolumeM3PerYear.toBits()}\n"
                )
            }
        }
    }

    private fun writeResultLakeShorelines(writer: ReplayDigestWriter, result: RegionalTerrainResult) {
        result.lakeShorelines.toSortedMap().forEach { (lakeId, geometry) ->
            writer.text(
                "LS|$lakeId|${geometry.waterSurfaceElevationM.toBits()}|${geometry.floodedAreaM2.toBits()}|" +
                    "${geometry.shorelineLengthM.toBits()}|${geometry.connectedComponents}|" +
                    "${geometry.regionBoundaryIntersections}|${geometry.maximumBedCorrectionM.toBits()}|" +
                    "${geometry.rasterizationAreaErrorBoundM2.toBits()}\n"
            )
            geometry.wetL1Cells.sorted().forEach { writer.text("LW|$lakeId|$it\n") }
            geometry.wetSubcellCoverage.toSortedMap().forEach { (cell, fraction) ->
                writer.text("LC|$lakeId|$cell|${fraction.toBits()}\n")
            }
            geometry.fractionalCellPolygons.toSortedMap().forEach { (cell, polygon) ->
                writer.text(
                    "LCP|$lakeId|$cell|${polygon.joinToString(";") { "${it.xM.toBits()},${it.yM.toBits()}" }}\n"
                )
            }
            geometry.submergedBedElevationM.toSortedMap().forEach { (cell, elevation) ->
                writer.text("LB|$lakeId|$cell|${elevation.toBits()}\n")
            }
            geometry.bathymetryAuditBySubcell.toSortedMap().forEach { (cell, audit) ->
                writer.text(
                    "BA|$lakeId|$cell|${audit.originalElevationM.toBits()}|" +
                        "${audit.conditionedElevationM.toBits()}|${audit.lakeBedCandidateElevationM.toBits()}|" +
                        "${audit.finalLakeBedElevationM.toBits()}|${audit.authoritativeWaterSurfaceM.toBits()}|" +
                        "${audit.totalEffectiveDisplacementM.toBits()}|${audit.waterDepthM.toBits()}|" +
                        "${audit.isWetSubcell}|${audit.withinTerrainBudget}\n"
                )
            }
            geometry.terrainReconciliationCorrectionBySubcellM.toSortedMap().forEach { (cell, correction) ->
                writer.text("LRC|$lakeId|$cell|${correction.toBits()}\n")
            }
            geometry.terrainFloodMeasurement?.let { measurement ->
                writer.text(
                    "TF|$lakeId|${measurement.floodedAreaM2.toBits()}|" +
                        "${measurement.shorelineLengthM.toBits()}|${measurement.seedCellCount}|" +
                        "${measurement.floodedCellsOutsideAuthoritativeFootprint}|" +
                        "${measurement.floodedBoundaryCellCount}|" +
                        "${measurement.minimumUniformRaiseToDryLeakM.toBits()}\n"
                )
                measurement.floodedCells.sorted().forEach { writer.text("TC|$lakeId|$it\n") }
            }
            geometry.shorelineSegments.forEach { segment ->
                writer.text(
                    "LE|$lakeId|${segment.x1M.toBits()}|${segment.y1M.toBits()}|" +
                        "${segment.x2M.toBits()}|${segment.y2M.toBits()}\n"
                )
            }
        }
    }
}
