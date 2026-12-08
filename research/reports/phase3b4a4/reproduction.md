# Reproduction

Run from the repository root:

```sh
./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.ChunkStreamingTest' --tests 'com.dungeonMaster.terrainresearch.SpatialTerrainContractTest'
./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.RegionalTerrainGeneratorTest.seed 24301 lake free region characterization fingerprint'
```

Observed outcomes: full core test 190/190, `ChunkStreamingTest` 23/23, `SpatialTerrainContractTest` 10/10, rendering tests 29/29, desktop tests 30/30, Android `compileDebugKotlin` PASS, and `architectureCheck` PASS. `:core:detektMain` failed with 132 findings; full configured core `detekt` and `check` failed with 277 findings. `check` stops at Detekt before downstream suites, so those suites were executed separately. No benchmark or allocation profiler was run.
