# Reproduction

The implementation depends on the existing Gradle wrapper and runtime environment.

```sh
./gradlew :core:test --tests com.dungeonMaster.terrainresearch.SpatialTerrainContractTest
./gradlew :core:test
```

The focused test exercises canonical ownership, stable chunk identity, and the established seed `24301`, region `(10,19)` lake-free case. The test emits `SPATIAL_CHUNK_METRICS` into its XML report. Test results are in `core/build/test-results/test/`.

No historic replay, large seed campaign, or standalone benchmark campaign is needed to reproduce this bounded check. `phase3a4b-final-report.md` documents the baseline runtime benchmark and unchanged inherited qualification.
