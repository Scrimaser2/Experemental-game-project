package com.dungeonMaster.terrainresearch

/** Process-level replay driver: parse options, run each seed in corpus order, then publish artifacts. */
internal object ReplayDriver {
    fun run(args: Array<String>) {
        val options = ReplayOptions.from(args)
        val artifacts = ReplayArtifacts(options.out, options.gzipLargeCsv)
        val provenance = ReplayProvenance.capture()
        options.selectedCases.groupBy({ it.first }, { it.second }).toSortedMap().forEach { (seed, transferIds) ->
            ReplaySeedRun(seed, transferIds, provenance, artifacts).run()
        }
        artifacts.publish()
        java.io.File(options.out, "replay-source-identity.json").writeText(provenance.sidecarJson())
    }
}
