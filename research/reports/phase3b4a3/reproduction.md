# Reproduction

Run from the repository root with one Gradle worker:

```bash
./gradlew :core:test :rendering:test :lwjgl3:test :android:compileDebugKotlin :lwjgl3:terrainRendererArchitectureCheck architectureCheck --no-parallel --max-workers=1
./gradlew :core:test --tests SpatialTerrainContractTest --tests ChunkStreamingTest --no-parallel --max-workers=1
./gradlew :core:detektMain --no-parallel --max-workers=1
./gradlew :rendering:detektMain --no-parallel --max-workers=1
./gradlew :lwjgl3:detektMain --no-parallel --max-workers=1
./gradlew check --no-parallel --max-workers=1
./gradlew :core:spatialStreamingBenchmark -PbenchmarkRevision=working-tree --no-parallel --max-workers=1
```

Observed test counts: core 188/188, rendering 29/29, desktop 30/30. Android compile and both architecture gates passed; architecture discovery counts and negative fixture results are in [static-analysis.md](static-analysis.md). `:core:detektMain` failed with 132 findings, with zero findings in scoped spatial/streaming/provider production components. The final standard `check` outcome is recorded in [static-analysis.md](static-analysis.md).

Benchmark comparison used 5 warmups and 31 samples on seed 24301, region (10,19), chunk (672,1248), one initialized provider cache, macOS x86_64 and OpenJDK 21.0.6. See [performance.md](performance.md) for before/after medians, standard deviations, allocations and limitations.

A desktop SDK warning noted that the SDK processor accepts XML through version 3 while an installed SDK file uses version 4; Android Kotlin compilation still passed.
