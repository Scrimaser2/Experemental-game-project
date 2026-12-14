# Baseline revisions and source identity

## Task baseline

- Branch: `codex/phase3b4a42`.
- Task baseline: `51c863afd9d615b351a029a9a544373602c4ffbe` (`docs(research): close phase 3B.4a.4.1c.1 lake evidence`).
- Initial implementation checkpoint: `939b705` (`Decompose global and regional hydrology stages`).
- Final production source revision: `3a353d3c30d59e4b4f032f7037a88db8f93410b2` (`Decompose remaining hydrology evidence stages`).
- The final characterization and complete suite ran against the exact tracked source tree subsequently committed as `3a353d3c30d59e4b4f032f7037a88db8f93410b2`; after those runs, no production source changed. Additional commits after it contain only reports, manifests and external-review packaging metadata.
- The verified implementation diff is `git diff 51c863afd9d615b351a029a9a544373602c4ffbe..3a353d3c30d59e4b4f032f7037a88db8f93410b2`; final per-file hashes are in `manifest.json`.
- Pre-existing user-owned untracked report preserved unchanged: `research/reports/phase3b4a3/final-report — копия.md`.
- Task evidence root: `research/reports/phase3b4a42/`.

The baseline commit is the latest revision named in the supplied phase request. Historical reports and review archives remain untouched.

## Target source SHA-256 at baseline

| Source | SHA-256 |
|---|---|
| `core/src/main/kotlin/com/dungeonMaster/generation/ConservativeHydrologyResolver.kt` | `0577b970ea95a8e46bc5375f4b8721fd9680d84072523327a6087919ade9344c` |
| `core/src/main/kotlin/com/dungeonMaster/geography/EffectiveHydrology.kt` | `96585ccd062b236d563556bcab6dee7092aaeb9c9c9b6af5a78bd29173bb0098` |
| `core/src/main/kotlin/com/dungeonMaster/geography/ConservativeRegionPartitioner.kt` | `31454c0ae75bdd9de539f7fc3949a0cfba19069cdf1dd7df9e84074ec74ec0d1` |
| `core/src/main/kotlin/com/dungeonMaster/geography/RegionalDrainageResolver.kt` | `7ec5b3e46bd0f335c83d1cae94f720a27338d4f4ae6314feb4161948565d1569` |
| `core/src/main/kotlin/com/dungeonMaster/geography/RegionalTerrainGenerator.kt` | `3dc32a36281183562150f315807c3c2b35e256e31e1e05b22b47813d36b0fe4f` |

The generator checksum matches the prior lake-phase baseline export, establishing that its accepted lake extraction is still the task starting point.

## Historical revisions retained

| Role | Revision |
|---|---|
| Historical regional implementation | `b0183f0247eba6f4d79bfb5b78b6c65695070eae` |
| Pre-routing extraction | `1cda2f3f971046b155b29a137e386b7f55fd5db5` |
| Extracted routing implementation | `225387939ac40d6a95321e5d8b4088a786a26f89` |
| Final routing production implementation | `08661c4dc1f9e730826fab9a6a65d7560fe43e43` |
| Routing acceptance closure evidence | `9cb9689ad9dde767dbb0b4826454b40c6761dd4f` |
| Native JVM qualification evidence | `4e9f6f46f99e58a615646a24fe56c523aee51653` |
| VPS qualification evidence | `3f1115075dffcda0276b7c8e6302c9312f586ad5` |
| Lake orchestration extraction | `0b7ed4ef6134ba6d914e0805b9e3e9ab6e0da102` |
| Lake orchestration evidence | `bfc4e4da66d8df18524337131fc218f0795224a3` |
| Lake contract verification implementation | `9464b0d0e5dfce92e79d636fe95874b735929bcc` |
| Final lake differential characterization | `262cdf357c1c34966160bcdad2c678a78be7b935` |
| Latest established evidence revision | `51c863afd9d615b351a029a9a544373602c4ffbe` |

## Baseline execution record

The exact baseline `:core:test :core:researchTest` command completed with exit code 0 using local Gradle 9.5.1, JDK 21, and `--offline`. Results were freshly generated before production edits and preserved under `test-results/baseline/`:

| Suite | XML files | Tests | Failures | Errors | Skips | Sum of reported suite seconds |
|---|---:|---:|---:|---:|---:|---:|
| `:core:test` | 39 | 247 | 0 | 0 | 0 | 618.37 |
| `:core:researchTest` | 6 | 85 | 0 | 0 | 0 | 241.12 |

The focused `HydrologyStateDifferentialCharacterizationTest` then ran on the unchanged baseline production source. Its XML is `characterization/baseline/hydrology-state.xml`; the extracted compact component fingerprints are `characterization/baseline/global-regional-state-fingerprints.txt`. One harness compile attempt failed on an incorrect test-only field name and executed no test; that field was corrected before the successful baseline harness run (1 test, 0 failures/errors/skips, 116.004 seconds).

Fresh baseline facts are separate from historical phase 3B.4a.4.1c.1 evidence. The Gradle wrapper needed direct local Gradle invocation because the wrapper's shared-cache lock is outside the writable sandbox; dependency resolution remained offline.

## Final candidate evidence

- Candidate source tree: `3a353d3c30d59e4b4f032f7037a88db8f93410b2`.
- Final functional suite: 394 tests, 60 XML files, 0 failures, 0 errors, 0 skips; complete XML and SHA-256 list are in `test-results/final-suite/complete-final-rerun/`.
- Final global differential: 18/18 exact component fingerprints; regional differential: 163 observation lines, all cache-mode/corpus assertions passed.
- Final architecture check: exit 0. Renderer architecture check and Android Kotlin compile: exit 0.
- Core Detekt main: 92 findings; full Core Detekt: 238 findings. Root `check`: exit 1 due Detekt in Core/LWJGL/Rendering/Research.
- Benchmark infrastructure unit tests: 26/26 passed.
- Evidence payload commit: `32458ba` (`Publish Phase 3B.4a.4.2 evidence`). This finalization commit records the payload commit in `manifest.json`; the detached manifest digest is in `manifest.sha256`. `manifest.json` ties packaged source files and XML outputs to their SHA-256 values.
