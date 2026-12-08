# Reproduction

Run from the repository root:

```sh
./gradlew :core:test :rendering:test :lwjgl3:test :android:compileDebugKotlin architectureCheck --no-daemon --console plain
./gradlew :core:researchTest --no-daemon --console plain
./gradlew :core:detektMain --no-daemon --console plain
./gradlew check --no-daemon --console plain
./gradlew :core:terrainPhase3A4bRuntimeBenchmark -PresearchArgs='research/build/artifacts/phase3b4a41-final 1' -Dterrain.research.export=FULL -Dterrain.research.fullBudgetBytes=10485760 --no-daemon --console plain
```

Observed: core 196/196, rendering 29/29, desktop 30/30, researchTest 84/84, Android compile and architectureCheck pass. DetektMain reports 131 pre-existing findings. Repository `check` fails at full core Detekt with 277 findings. Benchmark: five cases, one warm-up, one timed sample per mode; setup is separate, and complete compact output is under `metrics/final/`.

Pinned original case command:

```sh
./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.RegionalTerrainGeneratorTest.seed 24301 lake free region characterization fingerprint'
```
