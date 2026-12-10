# Phase 3B.4a.4.1c baseline identity

## Source revision

| Identity | Value |
|---|---|
| Task baseline `HEAD` | `3f1115075dffcda0276b7c8e6302c9312f586ad5` |
| Historical regional routing implementation | `08661c4dc1f9e730826fab9a6a65d7560fe43e43` |
| Baseline `RegionalTerrainGenerator.kt` SHA-256 | `8ea53beac931fe8b0eaac616e7e0e562e9362669ead18eabd4d60291c66b2f78` |
| Existing pinned real-region digest | `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` |
| Focused baseline test | `RegionalTerrainGeneratorTest`, 11 tests, 0 failures |

The working generator matched the file at the task baseline. `git diff 08661c4..HEAD -- RegionalTerrainGenerator.kt` was empty; the later baseline revision adds benchmark infrastructure and does not change this production file. The focused baseline run also included the existing procedural lake test and partial-edge/pinned characterization.

## Baseline harnesses

- General regional characterization: `core/src/test/kotlin/com/dungeonMaster/terrainresearch/RegionalTerrainGeneratorTest.kt`.
- Lake mathematical and geometry contracts: `core/src/researchTest/kotlin/com/dungeonMaster/terrainresearch/RegionalLakeContractTest.kt`.
- Lake graph assembly tests: `core/src/test/kotlin/com/dungeonMaster/terrainresearch/RegionalLakeGraphAssemblyTest.kt`.
- Benchmark profile and protocol: `benchmarks/profiles/regional-routing.json`, `benchmarks/execution-protocol.json`.
- Historical routing source and lake inventory: `research/reports/phase3b4a41b3/` and earlier phase reports.

The full RG01–RG07 corpus and an independent 32-case lake orchestration corpus were not available as one executable harness at baseline. Existing tests characterize several component contracts and a bounded procedural lake, but they do not prove every branch enumerated in LK01–LK32.

## Working tree protection

At task start, the only non-clean path was an untracked user report at `research/reports/phase3b4a3/final-report — копия.md`. It is unrelated to this phase and was preserved without staging or editing it.

## Candidate and characterization revisions

| Identity | Value |
|---|---|
| Production extraction commit | `0b7ed4ef6134ba6d914e0805b9e3e9ab6e0da102` |
| Focused characterization commit | `e6ef744903503b4893f7ecde034be54ba22eddd6` |
| Candidate generator SHA-256 | `3dc32a36281183562150f315807c3c2b35e256e31e1e05b22b47813d36b0fe4f` |
| Candidate functional XML total | 152 tests, 0 failures, 0 errors, 0 skipped across 20 XML files |
| Focused `RegionalTerrainGeneratorTest` run | 11 passed |
| Focused lake orchestration class | 9 passed |

The production source is unchanged by the characterization follow-up. The final evidence documentation and its commit identity are recorded at delivery. The untracked user report noted above remains outside this phase.

| Evidence content commit | `fc391e89bea928d8038f7bb11d3730df4eb86252` |
