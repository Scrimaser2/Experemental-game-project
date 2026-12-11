# Phase 3B.4a.4.1c.1 — Final report

## Result

Scoped functional result: `PHASE_3B4A41C1_REGIONAL_LAKE_CONTRACTS_CLOSED`.

The LK01–LK32 regional lake contract evidence gaps are closed for the direct and bounded representative checks recorded in this report set. The established historical partial-acceptance verdict remains intact. This result preserves the existing geographic qualification and restricted-source semantics.

## Scope and implementation

The only production changes are two internal observation seams in `RegionalLakePreparation.kt` and `RegionalLakeSpillwayFeedback.kt`. Their defaults call the same terrain sampler and drainage resolver with the same inputs and ordering. These seams support direct call-count and forwarding assertions. No hydrology formula, repair bound, qualification threshold, graph policy, or generation traversal changed.

Commits:

- `7d3860f` — baseline/evidence audit checkpoint.
- `9464b0d` — direct contract tests and the two narrow production seams.
- `262cdf3` — preserved RG05 aggregate digest assertion and final characterization evidence.

The exact pre-lake extraction comparison revision is `3f1115075dffcda0276b7c8e6302c9312f586ad5`; the final characterization source revision is `262cdf357c1c34966160bcdad2c678a78be7b935`. The production architecture and static checks ran at `9464b0d0e5dfce92e79d636fe95874b735929bcc`, before the final research-test-only assertion.

## Functional and deterministic evidence

- LK01–LK32 are recorded in the [acceptance matrix](acceptance-matrix.md) and [characterization matrix](lake-characterization-matrix.md), with detailed preparation, spillway failure, shoreline, graph, and publication ownership evidence linked from the [README](README.md).
- The direct ordinary Core additions cover 17 tests across five lake contract classes. The exact focused case inventory and XML hashes are in `test-results/final/focused-test-inventory.csv`.
- The same differential harness executed the RG01–RG07 corpus in an isolated pre-lake revision and the candidate: 18 generator invocations per revision, 126/126 component hashes, 18/18 structural identity records, and 18/18 aggregate digests matched. Each region also matched between uncached and shared-contract modes on both revisions. See [regional differential characterization](regional-differential-characterization.md).
- RG05 remains `UNSATISFIED_CONSTRAINTS`; the established aggregate digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec` is asserted across both revisions and cache modes.
- The expanded request-order check includes lake-bearing RG04, uses independent contexts for request-order and cache-mode checks, and rereads retained lake-inclusive snapshots after later generation calls.

## Verification

The final unfiltered command `./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test --rerun-tasks --continue --no-daemon --console plain` exited 0 on revision `262cdf3`. It passed 391 tests with no failures, errors, or skips across 59 preserved XML files: Core 247, Core research 85, rendering 29, and LWJGL 30. Task totals, commands, and per-file SHA-256 values are in `test-results/final/`.

`./gradlew architectureCheck` and `./gradlew :lwjgl3:terrainRendererArchitectureCheck` passed. The regional generation scope automatically discovered 119 compiled classes and detected all four existing negative fixture categories. `:android:compileDebugKotlin` passed. The benchmark protocol's 26 Python tests passed.

`./gradlew check` exited 1 at `:core:detekt` with 272 aggregate findings. The current Core main-source report has 126 findings, matching the pre-lake routing report's 126 identities after metric normalization; all ten extracted `RegionalLake*.kt` stage files have zero findings. No suppression, threshold, or baseline was changed. See [architecture](architecture-tests.md) and [static analysis](static-analysis.md).

## Remaining qualification and owner decision

Current lake performance is `NOT_PROVEN`. No controlled timing, allocation, or throughput campaign was run. The available differential method durations are single corpus executions and are not performance-gate evidence. Historical regional routing statuses and its owner-approved deferral to Phase 3B.4a.6 remain unchanged; that deferral does not include lake performance.

LK30 establishes partial-edge behavior through bounded synthetic preparation and shoreline orchestration. LK31 and LK32 cover the named RG01–RG07 corpus and actual lake-bearing RG04. These boundaries are explicit in [remaining debt](remaining-debt.md).

For consolidated lake-phase acceptance, the owner decision remains open: authorize a bounded matched-source lake performance campaign now, or defer it to a named phase. This report records neither approval. The recommended next development phase is **Phase 3B.4a.4.2 — Global and Regional Hydrology Component Decomposition**.

## Reproduction and package

Commands and source revisions are recorded in [reproduction](reproduction.md). Raw suite XML, fingerprints, static reports, architecture logs, source and test snapshots are retained in this report directory. The compact archive target is `~/Desktop/rpg_dev/rpg-architecture-phase3b4a41c1-compact.zip`.
