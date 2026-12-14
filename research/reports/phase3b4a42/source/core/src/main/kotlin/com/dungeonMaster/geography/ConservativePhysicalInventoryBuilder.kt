package com.dungeonMaster.geography

import com.dungeonMaster.generation.ConservativeHydrologyResultV1
import com.dungeonMaster.generation.ConservativeLakeSolver
import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.generation.HydrologyConfig

/** Reconstructs one global physical source/loss inventory from the conservative publication. */
internal object ConservativePhysicalInventoryBuilder {
    fun build(
        world: GeneratedWorld,
        resolved: ConservativeHydrologyResultV1,
        config: HydrologyConfig
    ): List<PhysicalCellInventory> {
        val size = world.size
        val area = config.cellAreaM2
        val lakeAt = resolved.lakeOwnerByCell
        val fractions = HashMap<Int, Double>()
        val termsByLake = resolved.lakeInputs.mapValues { (_, input) -> input.cells.associateBy { it.cellId } }
        resolved.lakes.forEach { (lake, solution) -> solution.floodedFractions.forEach { (cell, fraction) -> fractions[cell] = fraction } }
        return (0 until size * size).mapNotNull { cell ->
            val x = cell % size; val y = cell / size
            if (!world.fields.landMask[y][x]) return@mapNotNull null
            val precipitation = world.fields.precipitationMmPerYear[y][x].toDouble() * area / 1000.0
            val evaporationMm = minOf(world.fields.precipitationMmPerYear[y][x].toDouble(), world.fields.evaporationMmPerYear[y][x].toDouble() * 0.35)
            val infiltrationMm = minOf(world.fields.infiltrationMmPerYear[y][x].toDouble(), world.fields.precipitationMmPerYear[y][x].toDouble() - evaporationMm)
            val lake = lakeAt[cell]
            val fraction = fractions[cell] ?: 0.0
            val dry = 1.0 - fraction
            val dryEvaporation = evaporationMm * area / 1000.0 * dry
            val dryInfiltration = infiltrationMm * area / 1000.0 * dry
            val lakeTerms = lake?.let { termsByLake.getValue(it)[cell] }
            val lakeP = if (lakeTerms != null) lakeTerms.precipitationM3PerYear * fraction else 0.0
            val lakeEvaporation = if (lakeTerms != null) lakeTerms.evaporationM3PerYear * fraction else 0.0
            val lakeInfiltration = if (lakeTerms != null) lakeTerms.infiltrationM3PerYear * fraction else 0.0
            val volume = if (lakeTerms != null) ConservativeLakeSolver.cellVolumeM3(
                lakeTerms, resolved.lakes.getValue(lake!!).surfaceElevationM
            ) else 0.0
            val expected = world.fields.precipitationMmPerYear[y][x].toDouble() * area / 1000.0
            PhysicalCellInventory(cell, precipitation * dry + lakeP, dryEvaporation + dryInfiltration + lakeEvaporation + lakeInfiltration,
                lake?.toString(), lakeP, lakeEvaporation + lakeInfiltration, area, dry, fraction,
                dryEvaporation, dryInfiltration, lakeEvaporation, lakeInfiltration, volume, expected)
        }
    }
}
