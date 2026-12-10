# Reproduction

## Rebuild derived evidence

Run from the repository root with Python 3.11+:

```sh
python3 research/reports/phase3b4a41b2/benchmark/analyze.py
python3 research/reports/phase3b4a41b2/benchmark/audit_runtime_identity.py --work-root /private/tmp/phase3b4a41b2-pipeline3
python3 research/reports/phase3b4a41b2/benchmark/compare_detekt_identities.py
```

The analyzer rebuilds raw/process/block/interval/hash/anomaly tables from retained successful run evidence. The runtime audit checks source, loaded class, JVM, harness and sample identities.

## Re-run the fixed benchmark protocol

The runner creates isolated worktrees and expects an empty fresh work root. It uses absolute JDK paths recorded in `benchmark/run_native.py`; verify those installations before re-execution. A new complete campaign (not needed to inspect this evidence) can be started as follows:

```sh
python3 research/reports/phase3b4a41b2/benchmark/run_native.py --phase repeatability --work-root /private/tmp/phase3b4a41b2-repro
python3 research/reports/phase3b4a41b2/benchmark/run_native.py --phase priority --work-root /private/tmp/phase3b4a41b2-repro
python3 research/reports/phase3b4a41b2/benchmark/run_native.py --phase full --work-root /private/tmp/phase3b4a41b2-repro
```

The completed campaign used an isolated work root `/private/tmp/phase3b4a41b2-pipeline3`. It ran sequentially, with ten warmups and ten samples per case/mode. Individual exact Gradle commands and timestamps are retained in each `run-manifest.json` and `reproduction-command.txt`. Do not reuse the completed work root for a new campaign.

## Reproduce verification

```sh
./gradlew architectureCheck
./gradlew check
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test --rerun-tasks
./gradlew :android:compileDebugKotlin
```

The `check` failure is expected from inherited Detekt findings and is documented with identity comparison. The focused test and Android compile results listed in `functional-verification.md` passed.
