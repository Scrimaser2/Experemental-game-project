package com.dungeonMaster.terrainresearch

import java.io.File

/** Parsed command line: output directory, optional gzip artifacts and the selected replay corpus. */
internal class ReplayOptions private constructor(
    val out: File,
    val gzipLargeCsv: Boolean,
    val selectedCases: List<Pair<Long, String>>
) {
    companion object {
        private val cases = listOf(
            24301L to "raster:27905:28079", 24301L to "raster:26505:26679",
            24301L to "raster:25279:25105",
            31693L to "raster:2896:2720",
            31693L to "raster:1504:1328", 229668L to "raster:22567:22393",
            229668L to "raster:22560:22734", 229668L to "raster:22735:22734",
            229668L to "raster:22385:22559", 871107L to "raster:16760:16936",
            871107L to "raster:15360:15536", 871107L to "raster:16768:16944",
            285101L to "raster:22495:22321", 285101L to "raster:22487:22313"
        )

        fun from(args: Array<String>): ReplayOptions {
            val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2b-transit")
            val gzipLargeCsv = java.lang.Boolean.getBoolean("terrain.research.csv.gz")
            val caseFilter = args.getOrNull(1)?.split(',')?.mapNotNull { value ->
                val (seed, id) = value.split(':', limit = 2)
                    .let { if (it.size == 2) it[0].toLongOrNull() to it[1] else null to null }
                if (seed == null || id == null) null else seed to "raster:$id"
            }?.toSet()
            val selectedCases = caseFilter?.let { wanted -> cases.filter { it in wanted } } ?: cases
            require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
            out.mkdirs()
            return ReplayOptions(out, gzipLargeCsv, selectedCases)
        }
    }
}
