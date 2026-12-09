# Reproduction

Run from the repository root.

```sh
git show -s --format='%H %s' 0d05a524289c668225667f3ff78a42cb65933bc2
git show -s --format='%H %s' 08661c4dc1f9e730826fab9a6a65d7560fe43e43
git show -s --format='%H %s' b66048fd270acba7bfcfb6b1aeebbee195041aa1
./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.RegionalConflictAwarePathSearchTest' --tests 'com.dungeonMaster.terrainresearch.RegionalRouteEmbeddingTest' --tests 'com.dungeonMaster.terrainresearch.RegionalRoutingWorkspaceTest' --tests 'com.dungeonMaster.terrainresearch.RegionalTransitPortRelocatorTest' --tests 'com.dungeonMaster.terrainresearch.RegionalDrainageRepairCoordinatorTest' --no-daemon --console plain
./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.RegionalRequestOrderVerificationTest' --no-daemon --console plain
./gradlew :core:test :rendering:test :lwjgl3:test :research:test :android:compileDebugKotlin --continue --no-daemon --console plain
./gradlew architectureCheck --no-daemon --console plain
./gradlew check --no-daemon --console plain
```

Expected gates: core 221 pass, rendering 29, lwjgl3 30, research has no configured test suites, Android compile passes with SDK XML tooling warning, architecture passes, `check` fails from inherited 272 Detekt findings. Performance raw samples and protocols are retained in `performance/`; A/B/C hashes are in `characterization/`. The timing result is inconclusive, not a no-regression PASS.
