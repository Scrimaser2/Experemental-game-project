# Reproduction

Baseline worktree: `/Users/redcollar/.codex/worktrees/phase3b4a41b-baseline/rpg` at `1cda2f3`. Candidate: repository commit `225387939ac40d6a95321e5d8b4088a786a26f89`.

```sh
./gradlew :core:terrainPhase3A4bRuntimeBenchmark \
  -PresearchArgs='research/build/artifacts/phase3b4a41b-baseline 5' \
  --no-daemon --console plain

./gradlew :core:terrainPhase3A4bRuntimeBenchmark \
  -PresearchArgs='research/build/artifacts/phase3b4a41b-candidate 5' \
  --no-daemon --console plain
```

For individual samples without full export, set the same selection and 1 MiB diagnostic cap on both revisions:

```sh
-Dterrain.research.export=DIAGNOSTIC \
-Dterrain.research.selection=qualified-lake-free,spatial-transit,adaptive-routing,lake-bearing-scoped-balance,known-unsatisfied \
-Dterrain.research.diagnosticBudgetBytes=1048576
```

Verify the component comparison and regenerate normalized samples/deltas from the repository root:

```sh
python3 research/reports/phase3b4a41b/characterization/compare_runs.py
```

Verification commands:

```sh
./gradlew architectureCheck
./gradlew :core:detektMain
./gradlew :core:test :rendering:test :lwjgl3:test :research:test :android:compileDebugKotlin --continue --no-daemon --console plain
./gradlew check
```

`check` is expected to fail until existing Detekt debt is addressed; it was not weakened for this extraction.
