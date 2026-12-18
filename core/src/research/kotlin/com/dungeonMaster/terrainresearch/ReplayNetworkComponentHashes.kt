package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionalTerrainResult

/** Component hashes for physical ports, adaptive refinement, lake network and lake geometry. */
internal object ReplayNetworkComponentHashes {
    private fun component(name: String, records: ((String) -> Unit) -> Unit) =
        ReplayComponentHashes.component(name, records)

    private fun bits(value: Double) = ReplayComponentHashes.bits(value)

    private fun array(name: String, values: DoubleArray, emit: (String) -> Unit) =
        ReplayComponentHashes.array(name, values, emit)

    private fun intArray(name: String, values: IntArray, emit: (String) -> Unit) =
        ReplayComponentHashes.intArray(name, values, emit)

    fun physicalPortsAndConnectorsComponent(result: RegionalTerrainResult): String =
        component("physical_ports_and_connectors") { emit ->
            emitPhysicalPorts(result, emit)
            emitConnectors(result, emit)
        }

    fun emitPhysicalPorts(result: RegionalTerrainResult, emit: (String) -> Unit) {
            result.actualBoundaryFlowByChild.toSortedMap().forEach { (cell, value) ->
                emit("actual_child_flow|$cell|${bits(value)}")
            }
            result.expectedBoundaryFlowByChild.toSortedMap().forEach { (cell, value) ->
                emit("expected_child_flow|$cell|${bits(value)}")
            }
            result.importedBoundaryFlowByChild.toSortedMap().forEach { (cell, value) ->
                emit("imported_child_flow|$cell|${bits(value)}")
            }
            result.importedBoundaryFlowByTransfer.toSortedMap().forEach { (id, value) ->
                emit("imported_transfer_flow|$id|${bits(value)}")
            }
            result.actualBoundaryFlowByPort.toSortedMap().forEach { (id, value) ->
                emit("actual_port_flow|$id|${bits(value)}")
            }
            result.expectedBoundaryFlowByPort.toSortedMap().forEach { (id, value) ->
                emit("expected_port_flow|$id|${bits(value)}")
            }
            result.physicalBoundaryPorts.sortedWith(compareBy({ it.crossingId }, { it.direction })).forEach { p ->
                emit(
                    "port|${p.transferId}|${p.crossingId}|${p.crossingSequenceIndex}|${bits(p.crossingX_M)}|" +
                        "${bits(p.crossingY_M)}|${p.direction}|${bits(p.annualVolumeM3PerYear)}|${p.fromCell}|" +
                        "${p.toCell}|${p.adjacentChildCell}|${p.drainageDestinationChildCell}|" +
                        "${p.routingEntryChildCell}|${p.intermediateRegions.joinToString(";")}|" +
                        "${p.adaptiveConnectorPath.joinToString(";")}"
                )
            }
            result.spatialFlowContract?.ports.orEmpty().sortedBy { it.crossingId }.forEach { p ->
                emit(
                    "authority_port|${p.crossingId}|${bits(p.xM)}|${bits(p.yM)}|" +
                        "${bits(p.annualVolumeM3PerYear)}|${p.parentFromCell}|${p.parentToCell}|" +
                        "${p.parentDrainageDestination}"
                )
            }
    }

    fun emitConnectors(result: RegionalTerrainResult, emit: (String) -> Unit) {
            result.spatialFlowContract?.transitSegments.orEmpty().sortedBy { it.fromPortId }
                .forEach { emit("transit_segment|$it") }
            result.spatialFlowContract?.ownershipTransfers.orEmpty().sortedBy { it.id }.forEach { t ->
                emit(
                    "ownership_transfer|${t.id}|${t.fromCell}|${t.toCell}|${t.fromRegion}|${t.toRegion}|" +
                        "${bits(t.annualVolumeM3)}|${bits(t.crossingX_M)}|${bits(t.crossingY_M)}|" +
                        "${t.intermediateRegions.joinToString(";")}|${t.crossings.joinToString(";")}"
                )
            }
            result.typedAdaptiveConnectorRoutes.sortedBy { it.crossingId }.forEach { route ->
                emit(
                    "typed_route|${route.crossingId}|${route.terminalChildCell}|" +
                        "${bits(route.volumeM3PerYear)}|${bits(route.crossingConditionedElevationM)}"
                )
                route.vertices.forEach { v ->
                    emit(
                        "typed_vertex|${v.id}|${bits(v.xM)}|${bits(v.yM)}|${bits(v.originalElevationM)}|" +
                            "${bits(v.conditionedElevationM)}"
                    )
                }
            }
            result.sharedBoundaryElevationByCrossing.toSortedMap().forEach { (id, elevation) ->
                emit("shared_elevation|$id|${bits(elevation)}")
            }
    }

    fun adaptiveRefinementComponent(result: RegionalTerrainResult): String =
        component("adaptive_refinement") { emit ->
            result.adaptiveRefinementPatches.sortedBy { it.coarseCell }.forEach { patch ->
                emit("patch|${patch.coarseCell}|${patch.level}")
                patch.nodes.sortedBy { it.id }.forEach { node ->
                    emit(
                        "node|${node.id}|${bits(node.xM)}|${bits(node.yM)}|${bits(node.cellSizeM)}|" +
                            "${bits(node.elevationM)}|${bits(node.conditionedElevationM)}|" +
                            "${bits(node.precipitationM3PerYear)}|${bits(node.lossesM3PerYear)}|" +
                            "${bits(node.runoffM3PerYear)}"
                    )
                    node.sourceContributions.sortedWith(compareBy({ it.parentCell }, { it.destinationId }))
                        .forEach { c ->
                            emit("node_source|${c.parentCell}|${c.destinationId}|${bits(c.runoffM3PerYear)}")
                        }
                }
                patch.connectors.sortedBy { it.crossingId }.forEach { c ->
                    emit(
                        "patch_connector|${c.crossingId}|${c.nodeId}|${bits(c.xM)}|${bits(c.yM)}|" +
                            "${bits(c.volumeM3PerYear)}|${c.source}|${c.destination}"
                    )
                }
            }
            result.adaptiveFlowPaths.sortedBy { it.flowId }.forEach { path ->
                emit(
                    "flow_path|${path.flowId}|${path.destinationId}|${bits(path.volumeM3PerYear)}|" +
                        "${path.importedTransit}|${path.coarseTransitionChildCell}|" +
                        "${path.path.joinToString(";")}|${path.coarseContinuationChildCells.joinToString(";")}"
                )
            }
        }

    fun lakeNetworkComponent(result: RegionalTerrainResult): String =
        component("lake_network_and_transfers") { emit ->
            result.lakeInflowByTerminalCellM3PerYear.toSortedMap().forEach { (cell, value) ->
                emit("lake_terminal_inflow|$cell|${bits(value)}")
            }
            result.lakeInflowByLakeM3PerYear.toSortedMap().forEach { (lake, value) ->
                emit("lake_inflow|$lake|${bits(value)}")
            }
            result.lakeSpillwayOutflowM3PerYear.toSortedMap().forEach { (lake, value) ->
                emit(
                    "spillway|$lake|${bits(value)}|${result.lakeSpillwayOutletChildByLake[lake]}|" +
                        "${result.lakeSpillwayOutletNodeByLake[lake]}"
                )
            }
            result.regionalLakeGraph?.let { graph ->
                graph.nodes.sorted().forEach { emit("lake_node|$it") }
                graph.edges.sortedBy { it.id }.forEach { e ->
                    emit("lake_edge|${e.id}|${e.fromNode}|${e.toNode}|${e.kind}|${bits(e.annualVolumeM3PerYear)}")
                }
            }
        }

    fun lakeGeometryComponent(result: RegionalTerrainResult): String =
        component("lake_geometry_and_bathymetry") { emit ->
            emitLakeFootprints(result, emit)
            result.lakeShorelines.toSortedMap().forEach { (lake, g) ->
                emitLakeShorelineBase(lake, g, emit)
                emitLakeShorelineAudit(lake, g, emit)
            }
        }

    fun emitLakeFootprints(result: RegionalTerrainResult, emit: (String) -> Unit) {
            result.refinedLakeFootprints.toSortedMap().forEach { (lake, f) ->
                emit(
                    "footprint|$lake|${bits(f.authoritativeFloodedAreaM2)}|${bits(f.refinedFloodedAreaM2)}|" +
                        "${bits(f.absoluteAreaDiscrepancyM2)}|${bits(f.relativeAreaDiscrepancy)}|" +
                        "${f.connectedComponents}|${f.fractionalShorelineCellCount}|" +
                        "${f.regionBoundaryIntersectionCount}|${f.geometryValid}"
                )
                f.floodedCoverageByL1Cell.toSortedMap().forEach { (cell, value) ->
                    emit("coverage|$lake|$cell|${bits(value)}")
                }
                f.authoritativeParentFractions.toSortedMap().forEach { (cell, value) ->
                    emit("parent_fraction|$lake|$cell|${bits(value)}|${f.parentCellOwnership[cell]}")
                }
                f.physicalParentCells.sorted().forEach { emit("physical_parent|$lake|$it|${f.parentCellOwnership[it]}") }
            }
    }

    fun emitLakeShorelineBase(
        lake: String,
        g: com.dungeonMaster.geography.RegionalLakeShorelineGeometry,
        emit: (String) -> Unit
    ) {
                emit(
                    "shoreline|$lake|${bits(g.waterSurfaceElevationM)}|${bits(g.floodedAreaM2)}|" +
                        "${bits(g.shorelineLengthM)}|${g.connectedComponents}|${g.regionBoundaryIntersections}|" +
                        "${g.candidateSubcellCount}|${g.minimumCandidateTerrainM?.let(::bits)}|" +
                        "${g.maximumCandidateTerrainM?.let(::bits)}|${g.maximumWetTerrainM?.let(::bits)}|" +
                        "${bits(g.maximumBedCorrectionM)}|${bits(g.rasterizationAreaErrorBoundM2)}"
                )
                g.wetL1Cells.sorted().forEach { emit("wet_cell|$lake|$it") }
                g.wetSubcellCoverage.toSortedMap().forEach { (cell, value) ->
                    emit("wet_coverage|$lake|$cell|${bits(value)}")
                }
                g.fractionalCellPolygons.toSortedMap().forEach { (cell, polygon) ->
                    emit("fractional_polygon|$lake|$cell|${polygon.joinToString(";") { "${bits(it.xM)},${bits(it.yM)}" }}")
                }
                g.submergedBedElevationM.toSortedMap().forEach { (cell, value) ->
                    emit("bed|$lake|$cell|${bits(value)}")
                }
                g.bedCorrectionBySubcellM.toSortedMap().forEach { (cell, value) ->
                    emit("bed_correction|$lake|$cell|${bits(value)}")
                }
    }

    fun emitLakeShorelineAudit(
        lake: String,
        g: com.dungeonMaster.geography.RegionalLakeShorelineGeometry,
        emit: (String) -> Unit
    ) {
                g.bathymetryAuditBySubcell.toSortedMap().forEach { (cell, a) ->
                    emit(
                        "bathymetry|$lake|$cell|${bits(a.originalElevationM)}|${bits(a.conditionedElevationM)}|" +
                            "${bits(a.lakeBedCandidateElevationM)}|${bits(a.finalLakeBedElevationM)}|" +
                            "${bits(a.authoritativeWaterSurfaceM)}|${bits(a.hydrologicalCorrectionM)}|" +
                            "${bits(a.additionalBedCorrectionM)}|${bits(a.totalEffectiveDisplacementM)}|" +
                            "${bits(a.waterDepthM)}|${a.isWetSubcell}|${a.withinTerrainBudget}"
                    )
                }
                g.terrainReconciliationCorrectionBySubcellM.toSortedMap().forEach { (cell, value) ->
                    emit("terrain_correction|$lake|$cell|${bits(value)}")
                }
                g.terrainFloodMeasurement?.let { m ->
                    emit(
                        "terrain_flood|$lake|${bits(m.floodedAreaM2)}|${bits(m.shorelineLengthM)}|" +
                            "${m.seedCellCount}|${m.floodedCellsOutsideAuthoritativeFootprint}|" +
                            "${m.floodedBoundaryCellCount}|${bits(m.minimumUniformRaiseToDryLeakM)}"
                    )
                    m.floodedCells.sorted().forEach { emit("terrain_wet_cell|$lake|$it") }
                }
                g.shorelineSegments.forEach { s ->
                    emit("shoreline_segment|$lake|${bits(s.x1M)}|${bits(s.y1M)}|${bits(s.x2M)}|${bits(s.y2M)}")
                }
    }
}
