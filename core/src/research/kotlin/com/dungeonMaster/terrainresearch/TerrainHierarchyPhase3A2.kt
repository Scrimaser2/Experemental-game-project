package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

/** Bounded seed pilot. A global conservative solution is constructed once per seed and reused. */
object TerrainHierarchyPhase3A2 {
    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2")
        val cellSizeM = args.getOrNull(1)?.toIntOrNull() ?: 250
        val regionSizeM = args.getOrNull(2)?.toDoubleOrNull() ?: 16_000.0
        val seeds = args.getOrNull(3)?.split(',')?.filter { it.isNotBlank() }?.map(String::toLong)
            ?: listOf(24301L, 31693L, 229668L, 871107L, 285101L)
        val includeLakeRegions = args.getOrNull(4)?.toBooleanStrictOrNull() ?: false
        val detail2KmAmplitudeM = args.getOrNull(5)?.toDoubleOrNull() ?: 12.0
        val detail1KmAmplitudeM = args.getOrNull(6)?.toDoubleOrNull() ?: 4.0
        require(cellSizeM == 125 || cellSizeM == 250)
        require(regionSizeM > 0.0 && seeds.isNotEmpty())
        val options = Phase3A2Options(out, cellSizeM, regionSizeM, seeds, includeLakeRegions, detail2KmAmplitudeM, detail1KmAmplitudeM)
        require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
        out.mkdirs()
        val outputs = Phase3A2Outputs()
        for (seed in seeds) Phase3A2SeedReplay(seed, out, options, outputs).run()
        writePhase3A2Outputs(out, options, outputs)
    }
}
