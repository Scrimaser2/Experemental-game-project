# Reproduction

Run from the repository root with one Gradle worker:

```bash
./gradlew :core:test :rendering:test :lwjgl3:test :android:compileDebugKotlin :lwjgl3:terrainRendererArchitectureCheck architectureCheck --no-parallel --max-workers=1
./gradlew :core:test --tests SpatialTerrainContractTest --tests ChunkStreamingTest --no-parallel --max-workers=1
./gradlew :core:detektMain --no-parallel --max-workers=1
./gradlew :rendering:detektMain --no-parallel --max-workers=1
./gradlew :lwjgl3:detektMain --no-parallel --max-workers=1
./gradlew check --no-parallel --max-workers=1
```

Observed test counts: core 183/183, rendering 29/29, desktop 30/30. The final focused spatial and streaming runs passed 9 + 18 tests. Android compile and both architecture gates passed. `:core:detektMain` failed with 137 findings; rendering and desktop production Detekt each failed with 7 unrelated findings. The final standard `check` failed in core Detekt with 281 issues.

A desktop SDK warning noted that the SDK processor accepts XML through version 3 while an installed SDK file uses version 4; Android Kotlin compilation still passed.
