package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

internal data class TerrainNoiseOptions(
    val id: String,
    val count: Int,
    val pilot: Boolean,
    val seeds: List<Long>,
    val variants: List<TerrainNoiseConfig>,
    val mode: TerrainClimateMode,
    val png: Boolean,
    val out: File,
    val calibrationSeeds: List<Long>
)

internal object TerrainNoiseOptionParser {
    fun parse(args: Array<String>): TerrainNoiseOptions {
        val o = args.mapNotNull { it.removePrefix("--").takeIf { a -> '=' in a } }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val id = o["id"] ?: "noise-benchmark-v1"
        val count = o["count"]?.toInt() ?: 200
        val pilot = o["pilot"]?.toBooleanStrictOrNull() ?: false
        val seeds = parseSeeds(o, count)
        require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size)
        val variants = parseVariants(o)
        require(variants.distinct().size == variants.size) { "Variant list must not contain duplicates" }
        validateRidgedPrerequisite(o, variants, seeds)
        val mode = TerrainClimateMode.valueOf((o["climate-mode"] ?: "controlled").uppercase())
        val png = o["png"]?.toBooleanStrictOrNull() ?: true
        val out = File(o["out"] ?: "research/build/artifacts/$id").canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Refusing to overwrite non-empty directory $out" }
        out.mkdirs()
        val calibrationSeeds = o["calibration-seeds"]?.split(',')?.map(String::toLong) ?: (0 until 24).map { 900_001L + it * 104_729L }
        require(calibrationSeeds.isNotEmpty() && calibrationSeeds.distinct().size == calibrationSeeds.size && calibrationSeeds.none { it in seeds }) { "Calibration and evaluation seeds must be distinct" }
        return TerrainNoiseOptions(id, count, pilot, seeds, variants, mode, png, out, calibrationSeeds)
    }

    private fun parseSeeds(o: Map<String, String>, count: Int): List<Long> =
        o["seeds"]?.split(',')?.map(String::toLong)
            ?: (0 until count).map { it * 7919L + 17L }.let { if (24301L in it) it else it.dropLast(1) + 24301L }

    private fun parseVariants(o: Map<String, String>): List<TerrainNoiseConfig> =
        o["variants"]?.split(',')?.map { TerrainNoiseConfig.valueOf(it.uppercase().replace('-', '_')) }
            ?: listOf(
                TerrainNoiseConfig.VALUE_PRODUCTION, TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE,
                TerrainNoiseConfig.VALUE_FBM5, TerrainNoiseConfig.SIMPLEX_FBM5,
                TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED, TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED
            )

    /** G-only runs must be backed by a successful full A-F evaluation manifest and matching seeds. */
    private fun validateRidgedPrerequisite(o: Map<String, String>, variants: List<TerrainNoiseConfig>, seeds: List<Long>) {
        if (TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED !in variants) return
        val coreMatrix = TerrainNoiseConfig.entries.filter { it != TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED }
        if (variants.size == 1) {
            validateSingleRidgedManifest(o, seeds)
        } else {
            require(variants.containsAll(coreMatrix)) { "G may only run with the complete A-F matrix or after a successful A-F manifest" }
        }
    }

    private fun validateSingleRidgedManifest(o: Map<String, String>, seeds: List<Long>) {
        val afManifestFile = File(o["after-af-manifest"] ?: error("G-only runs require --after-af-manifest from a successful full A-F evaluation")).canonicalFile
        require(afManifestFile.isFile) { "A-F prerequisite manifest does not exist: $afManifestFile" }
        val afManifest = afManifestFile.readText()
        require(
            Regex("\\\"pilot\\\"\\s*:\\s*false").containsMatchIn(afManifest) &&
                Regex("\\\"completedRows\\\"\\s*:\\s*1200").containsMatchIn(afManifest) &&
                Regex("\\\"failedRows\\\"\\s*:\\s*0").containsMatchIn(afManifest)
        ) { "G requires a successful full 1200-row A-F evaluation" }
        val afSeeds = File(afManifestFile.parentFile, "evaluation-seeds.csv").readLines().drop(1).filter { it.isNotBlank() }.map { it.substringAfter(',').toLong() }
        require(afSeeds == seeds) { "G evaluation seeds must exactly match the completed A-F experiment" }
    }
}
