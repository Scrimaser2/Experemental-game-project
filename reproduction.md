# Reproduction

From the repository root:

```sh
./gradlew :core:test --no-daemon
./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.SpatialTerrainContractTest' --tests 'com.dungeonMaster.terrainresearch.Phase3A4d1AcceptanceTest' --no-daemon
```

The complete normal core suite ran on the final source revision: 26 suites, 235 tests, 0 failures/errors/skips. Focused spatial + acceptance suites: 12 tests passed. The full Phase 3A.4a replay and broad seed campaigns were not run.

The allocation regression test reproduces the previous per-point pattern with `originalElevationM()[index]` and `conditionedElevationM()[index]` and compares it with `originalAt(index)` / `conditionedAt(index)` using JVM `ThreadMXBean`. Sampling measurements use two warm-ups before one post-warm-up observation per spacing.

Relevant source history: Phase 3A.4d implementation `416e52d`; Phase 3A.4d review report HEAD before this task `b182771`. The Phase 3A.4a verdict remains `PHASE_3A4A_PARTIALLY_QUALIFIED`.
