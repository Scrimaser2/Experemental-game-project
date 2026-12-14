package com.dungeonMaster.generation

/** Versioned, opt-in physical lake resolution. The legacy production resolver remains authoritative. */
internal data class ConservativeHydrologyResultV1(
    val lakes: Map<Int, ConservativeLakeSolution>,
    val lakeOwnerByCell: Map<Int, Int>,
    val lakeInputs: Map<Int, ConservativeLakeInput>,
    val cascadeNodes: List<ConservativeLakeCascadeNode>,
    val terminalDischargeM3PerYear: Double,
    val routingReceivers: IntArray = intArrayOf(),
    /** Priority-Flood conditioned surface used to route otherwise trapped depression minima. */
    val conditionedSurface: FloatArray = floatArrayOf()
)

/** Owns lake cell membership and resolves the connected lake system using conservative annual balances. */
internal object ConservativeHydrologyResolver {
    const val VERSION = "conservative-lake-v2-unified-drainage"

    fun resolve(cascade: List<ConservativeLakeCascadeNode>): ConservativeHydrologyResultV1 {
        val ownership = HashMap<Int, Int>()
        cascade.forEach { lake ->
            require(lake.id >= 0) { "Lake IDs must be nonnegative" }
            lake.input.cells.forEach { cell ->
                val previous = ownership.putIfAbsent(cell.cellId, lake.id)
                require(previous == null) { "Overlapping lake ownership for cell ${cell.cellId}: lakes $previous and ${lake.id}" }
            }
        }
        val routed = ConservativeCascadeRouter.route(cascade)
        require(routed.solutions.keys == cascade.map { it.id }.toSet()) { "Conservative solver left unresolved lakes" }
        return ConservativeHydrologyResultV1(routed.solutions, ownership,
            cascade.associate { it.id to it.input }, cascade, routed.terminalDischargeM3PerYear)
    }

    /** Rebuilds candidate lake ownership and balance terms from the generated terrain and legacy D8 inventory. */
    fun resolveTerrain(fields: NoiseFields, legacy: Hydrology, config: HydrologyConfig): ConservativeHydrologyResultV1 {
        require(fields.size == legacy.gridSize)
        val size = fields.size
        val total = size * size
        val area = config.cellAreaM2
        val basins = legacy.basins
        if (basins.isEmpty()) return ConservativeHydrologyResultV1(emptyMap(), emptyMap(), emptyMap(), emptyList(), 0.0, legacy.downstream.copyOf(), legacy.filledHeight.copyOf())
        val basinRouting = ConservativeBasinRoutingPreparation.prepare(basins, size, total, legacy.downstream)
        val candidateBasinAt = basinRouting.candidateBasinAt
        val routingReceivers = basinRouting.routingReceivers
        val basinTerms = ConservativeBasinPhysicalTermPreparation.prepare(basins, fields, config, size)
        val terrestrialRouting = ConservativeTerrestrialRunoffRouting.prepare(fields, size, total, area, routingReceivers)
        val basinCascade = ConservativeBasinCascadeTopologyPreparation.prepare(basins, candidateBasinAt, routingReceivers)
        val cascadeResult = ConservativeBasinCascadeSolver.solve(
            ConservativeBasinCascadeInput(
                basins = basins,
                basinRouting = basinRouting,
                basinTerms = basinTerms,
                terrestrialRouting = terrestrialRouting,
                basinCascade = basinCascade,
                fields = fields,
                size = size,
                minimumLakeAreaCells = config.minimumLakeAreaCells
            )
        )
        return ConservativeHydrologyResultV1(
            cascadeResult.solutions, cascadeResult.ownership, cascadeResult.inputs, cascadeResult.nodes,
            cascadeResult.terminalDischargeM3PerYear, cascadeResult.routingReceivers, legacy.filledHeight.copyOf()
        )
    }
}
