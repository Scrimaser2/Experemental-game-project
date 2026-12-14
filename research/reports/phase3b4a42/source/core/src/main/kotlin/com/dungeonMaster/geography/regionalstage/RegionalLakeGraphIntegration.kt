package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

internal data class RegionalLakeGraphEvidence(
    val graph: RegionalLakeGraph,
    val validation: RegionalLakeGraphValidation
)

internal data class RegionalLakeGraphIntegrationInput(
    val drainage: RegionalDrainageResult,
    val routing: RegionalRoutingResult,
    val region: RegionId,
    val spatialPorts: List<SpatialBoundaryPort>,
    val importedByPort: Map<String, Double>,
    val actualByPort: Map<String, Double>,
    val cascadeOutflowByCrossing: Map<String, Double>,
    val lakeIdByTerminalChild: Map<Int, String>,
    val lakeInflowByTerminalCell: Map<Int, Double>,
    val lakeSpillwayOutflowByLake: Map<String, Double>,
    val lakeSpillwayOutletChildByLake: Map<String, Int>,
    val lakeCascadeTransfers: List<RegionalLakeCascadeTransfer>,
    val lakeSpillwayOutletNodeByLake: Map<String, String>
)

/** Integrates lake and physical-port edges after routing publication. */
internal class RegionalLakeGraphIntegration {
    fun assemble(input: RegionalLakeGraphIntegrationInput): RegionalLakeGraphEvidence {
        val physicalPortGraphEdges = buildList {
            input.spatialPorts.sortedBy { it.crossingId }.forEach { port ->
                val portNode = "port:${port.crossingId}"
                if (port.sourceRegion == input.region) {
                    val volume = (input.actualByPort[port.crossingId] ?: 0.0) -
                        (input.cascadeOutflowByCrossing[port.crossingId] ?: 0.0)
                    if (volume > 1e-9) add(RegionalLakeGraphEdge(
                        "physical-port-out:${port.crossingId}",
                        "cell:${input.routing.crossingChild.getValue(port.crossingId)}", portNode,
                        RegionalLakeEdgeKind.PHYSICAL_PORT, volume))
                }
                if (port.destinationRegion == input.region) {
                    val volume = input.importedByPort[port.crossingId] ?: port.annualVolumeM3PerYear
                    if (volume > 1e-9) {
                        val entry = input.routing.adaptiveRoutingEntryByPort[port.crossingId]
                            ?: input.routing.portChildByTransferId[port.parentTransferId]
                            ?: input.routing.crossingChild.getValue(port.crossingId)
                        val destinationNode = "cell:$entry"
                        add(RegionalLakeGraphEdge("physical-port-in:${port.crossingId}", portNode, destinationNode,
                            RegionalLakeEdgeKind.PHYSICAL_PORT, volume))
                    }
                }
            }
        }
        val graph = RegionalLakeGraphAssembly().assemble(
            input.drainage, input.lakeIdByTerminalChild, input.lakeInflowByTerminalCell, input.lakeSpillwayOutflowByLake,
            input.lakeSpillwayOutletChildByLake, input.lakeCascadeTransfers, input.lakeSpillwayOutletNodeByLake,
            physicalPortGraphEdges
        )
        val validation = RegionalLakeGraphValidator.validate(
            graph,
            input.lakeSpillwayOutletChildByLake.mapValues { (_, child) -> "cell:$child" } + input.lakeSpillwayOutletNodeByLake
        )
        return RegionalLakeGraphEvidence(graph, validation)
    }
}
