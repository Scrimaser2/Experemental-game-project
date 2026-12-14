# Complete final test suite inventory

## Functional suites

Executed without filters using `--rerun-tasks --continue --no-daemon --console=plain` against test commit `f3168e7f0bfa0fd0ef3b3a2805c6dc8948028826`, local Gradle 9.5.1 offline and JDK 21. Complete XML is preserved under `test-results/final-suite/`; per-file SHA-256 entries and `suite-summary.json` accompany it.

| Gradle task | XML files | Tests | Failures | Errors | Skips |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 45 | 282 | 0 | 0 | 0 |
| `:core:researchTest` | 7 | 86 | 0 | 0 | 0 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 |
| **Total** | **66** | **427** | **0** | **0** | **0** |

The prior established suite total was 394. This run adds 33 contract tests across six new classes, matching the `core-test` delta (249 → 282); researchTest, renderingTest and lwjgl3Test are unchanged. No existing test was removed, skipped or weakened.

## New task-owned tests

| Test class | Tests | Matrix rows |
|---|---:|---|
| `GlobalBasinCascadeContractTest` | 6 | GH03, GH05, GH06, GH08, GH10 |
| `EffectiveHydrologyOrderingAndSpatialTest` | 4 | GH15, GH18 |
| `RegionalDrainageContractTest` | 8 | RD01, RD02, RD03, RD05, RD07, RD10, RD21, RD22 |
| `RegionalPartitionContractTest` | 6 | RP08, RP11, RP17, RP21, RP22 |
| `RegionalOrchestrationEvidenceContractTest` | 6 | RO01, RO02, RO07, RO11, RO12, RO13, RO14, RO16 |
| `GlobalHydrologyRetainedContractTest` | 3 | GH25, RP24, RP01/inventory and duplicate topology |

All classes are in `core/src/test/kotlin/com/dungeonMaster/terrainresearch/`. They are ordinary JUnit 5 tests and run in the standard `:core:test` task.

## Additional verification

- `python3 -m unittest discover -s benchmarks/tests -v`: 26 tests, pass.
- `:android:compileDebugKotlin`: pass; SDK reported an XML version 4 warning.
- `architectureCheck`: pass.
- `:lwjgl3:terrainRendererArchitectureCheck`: pass.
- `:core:detektMain`: fail with 92 inherited findings; identity set unchanged.
- `:core:detekt`: fail with 238 inherited findings; identity set unchanged.
- `:research:detekt`: fail with 18 inherited findings; identity set unchanged.
- `:rendering:detekt`: fail with 7 inherited findings; identity set unchanged.
- `:lwjgl3:detekt`: fail with 4 inherited findings; identity set unchanged.
- Root `check`: fail on the inherited Detekt findings; independently executed functional and architecture gates pass.

The exact XML SHA-256 manifest is `test-results/final-suite/xml-sha256.txt`. Differential XML and observation files are also preserved under `characterization/final-current-source/`.
