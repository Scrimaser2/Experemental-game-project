package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.*
import java.io.File

/** CLI options, experiment plan and provenance for the terrain baseline collector. */
internal object TerrainResearchOptions {

    internal data class ExperimentPlan(
        val id: String,
        val out: File,
        val seeds: List<Long>,
        val pngEnabled: Boolean,
        val practicalEffects: Map<String, Double>,
        val minEffects: String,
        val generatorConfig: String,
        val config: String,
        val hash: String,
        val generatorHash: String
    )

    internal data class ReportRequest(val dir: File, val id: String, val hash: String, val seeds: List<Long>, val target: File)

    fun parse(args: Array<String>): Map<String, String> =
        args.mapNotNull { arg -> arg.substringAfter("--", "").takeIf { it.contains('=') } }
            .associate { it.substringBefore('=') to it.substringAfter('=') }

    fun buildPlan(options: Map<String, String>): ExperimentPlan {
        val id = options["id"] ?: "terrain-baseline-v1"
        val count = options["count"]?.toInt() ?: 200
        val pngEnabled = options["png"]?.toBooleanStrictOrNull() ?: true
        val out = File(options["out"] ?: "research/build/artifacts/$id").canonicalFile
        require(count > 0)
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Refusing to overwrite non-empty experiment directory: $out" }
        out.mkdirs()
        val seeds = options["seeds"]?.split(',')?.map(String::toLong)
            ?: (0 until count).map { it.toLong() * 7919L + 17L }
                .let { list -> if (24301L in list || count != 200) list else list.dropLast(1) + 24301L }
        require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size) { "Seed list must be non-empty and contain no duplicates" }
        File(out, "seeds.csv").writeText(
            "schema_version,seed\n" + seeds.joinToString("\n") { "${TerrainResearchCommon.RESULT_SCHEMA},$it" } + "\n"
        )
        val minEffects = options.filterKeys { it.startsWith("min-effect-") }
            .toSortedMap().entries.joinToString(",") { "${it.key}=${it.value}" }
        val practicalEffects = options.filterKeys { it.startsWith("min-effect-") }.mapKeys { it.key.removePrefix("min-effect-") }
            .mapValues { it.value.toDouble() }
        require(practicalEffects.values.all { it.isFinite() && it >= 0.0 }) { "Minimum practical effects must be finite non-negative numbers" }
        val terrainConfig = "continentLayouts=4;landness=shape+continentalNoise*0.19;landThreshold=0;height=0.43+max(shape,-0.2)*0.25+noise(2.4)*0.46+noise(7)*0.13;warp=0.15"
        val climateConfig = "temperature=clamp(1-abs(ny-0.5)*1.8+noise*0.24);moisture=clamp(0.5+noise(1.1)*0.95);precipitation=clamp(90+humidity*1260+max(elevationNoise,0)*140,50,1800);evaporation=70+temperature*980;infiltration=35+humidity*115"
        val generatorConfig =
            "size=${TerrainResearchCommon.SIZE}|cellSizeMeters=${TerrainResearchCommon.CELL_METERS}|terrainVersion=1|hydrologyVersion=1|climateVersion=1|noise=VALUE+DOMAIN_WARPING|terrainConfig=$terrainConfig|climateConfig=$climateConfig|routing=D8|riverGeometry=CURRENT|hydrologyConfig=${HydrologyConfig()}"
        val config =
            "resultSchema=${TerrainResearchCommon.RESULT_SCHEMA}|generatorConfigHash=${TerrainResearchCommon.sha256(generatorConfig)}|warmups=1|repeats=5|bootstrapIterations=2000|bootstrapSeed=24301|minimumPracticalEffects=$minEffects|png=$pngEnabled|visualSamples=min_median_max_land_fraction+24301|seedSet=${seeds.joinToString(",")}"
        return ExperimentPlan(
            id = id,
            out = out,
            seeds = seeds,
            pngEnabled = pngEnabled,
            practicalEffects = practicalEffects,
            minEffects = minEffects,
            generatorConfig = generatorConfig,
            config = config,
            hash = TerrainResearchCommon.sha256(config),
            generatorHash = TerrainResearchCommon.sha256(generatorConfig)
        )
    }

    /**
     * Resolves a `--report-from` request. The saved experiment directory is immutable:
     * the canonical target must not be the source directory or any descendant of it
     * (the original check only rejected exact equality; the containment rule is the
     * narrow, documented path-safety correction for this continuation).
     */
    fun reportRequest(options: Map<String, String>): ReportRequest {
        val dir = File(options.getValue("report-from")).canonicalFile
        val manifest = File(dir, "manifest.json").readText()
        TerrainResearchReport.requireReportSchema(manifest)
        val id = Regex("\\\"experimentId\\\":\\\"([^\\\"]+)\\\"").find(manifest)?.groupValues?.get(1)
            ?: error("experimentId missing in manifest")
        val hash = Regex("\\\"configHash\\\":\\\"([^\\\"]+)\\\"").find(manifest)?.groupValues?.get(1)
            ?: error("configHash missing in manifest")
        val seeds = File(dir, "seeds.csv").readLines().drop(1).filter { it.isNotBlank() }
            .map { it.substringAfter(',').toLong() }
        val target = File(options["report-out"] ?: error("--report-out is required; saved experiment directories are immutable")).canonicalFile
        require(!isWithin(target, dir)) { "Report output must be outside the experiment directory" }
        return ReportRequest(dir, id, hash, seeds, target)
    }

    private fun isWithin(candidate: File, dir: File): Boolean {
        val dirPath = dir.absolutePath
        val candidatePath = candidate.absolutePath
        return candidatePath == dirPath || candidatePath.startsWith(dirPath + File.separator)
    }

    internal data class Provenance(
        val gitCommit: String?,
        val gitDirty: Boolean?,
        val implementationHash: String
    )

    fun provenance(): Provenance {
        val repoRoot = repoRoot()
        fun command(vararg args: String): Pair<Boolean, String> = runCatching {
            val process = ProcessBuilder(*args).directory(repoRoot).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText().trim()
            (process.waitFor() == 0) to output
        }.getOrElse { false to "" }
        val (commitOk, commitText) = command("git", "rev-parse", "HEAD")
        val gitCommit = commitText.takeIf { commitOk && it.isNotBlank() }
        val (statusOk, statusText) = command("git", "status", "--porcelain")
        val gitDirty: Boolean? = if (statusOk) statusText.isNotEmpty() else null
        return Provenance(gitCommit, gitDirty, implementationHash(repoRoot))
    }

    fun repoRoot(): File = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main/kotlin").isDirectory }
        ?: error("Unable to locate repository root from ${System.getProperty("user.dir")}")

    private fun implementationHash(repoRoot: File): String {
        val sourceInputs = listOf("core/src/main/kotlin", "core/src/main/java")
            .map { File(repoRoot, it) }.filter { it.exists() }
            .flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.toList() }
            .sortedBy { it.relativeTo(repoRoot).invariantSeparatorsPath }
        val canonical = sourceInputs.joinToString("\n") { f ->
            "${f.relativeTo(repoRoot).invariantSeparatorsPath}\u0000${f.readText(Charsets.UTF_8)}"
        }
        return TerrainResearchCommon.sha256(canonical)
    }

    fun writeManifest(plan: ExperimentPlan) {
        val prov = provenance()
        val json = TerrainResearchCommon::json
        val gitCommitJson = prov.gitCommit?.let { json(it) } ?: "null"
        File(plan.out, "manifest.json").writeText(
            """{
  "schemaVersion":1,"resultSchemaVersion":${TerrainResearchCommon.RESULT_SCHEMA},"experimentId":${json(plan.id)},"configHash":"${plan.hash}","generatorConfigHash":"${plan.generatorHash}","seedCount":${plan.seeds.size},
  "implementation":{"gitCommit":$gitCommitJson,"gitDirty":${prov.gitDirty?.toString() ?: "null"},"javaVersion":${json(System.getProperty("java.version"))},"jvm":${json(System.getProperty("java.vm.name"))},"kotlinVersion":${json(KotlinVersion.CURRENT.toString())},"implementationHash":${json(prov.implementationHash)},"implementationHashScope":"all core Kotlin and Java source files","implementationHashAlgorithm":"SHA-256 over sorted normalized relative paths and file contents"},
  "seedListFile":"seeds.csv","worldGeneration":{"terrainVersion":1,"hydrologyVersion":1,"climateVersion":1,"resolution":${TerrainResearchCommon.SIZE},"cellSizeMeters":${TerrainResearchCommon.CELL_METERS}},
  "algorithms":{"noise":"VALUE+DOMAIN_WARPING","flowRouting":"D8","riverGeometry":"CURRENT"},
  "climate":{"precipitation":"90 + humidity*1260 + positive elevation noise*140 mm/year, clamped 50..1800","evaporation":"70 + temperature*980 mm/year","infiltration":"35 + humidity*115 mm/year","temperature":"latitude gradient + value noise"},
  "performance":{"warmups":1,"measuredRepeats":5,"bootstrapIterations":2000,"bootstrapSeed":24301},"diagnostics":{"pngEnabled":${plan.pngEnabled},"selection":"minimum,median,maximum land fraction plus seed 24301"},"minimumPracticalEffects":${json(plan.minEffects)},"generatorConfigCanonical":${json(plan.generatorConfig)},"configCanonical":${json(plan.config)}
}"""
        )
    }
}
