# Phase 3B.4a.1 final implementation report

## Verdict

`PHASE_3B4A1_ARCHITECTURE_PARTIALLY_ACCEPTED`

This implementation adds enforceable module/classpath gates, Detekt integration, safe bounded CPU mesh scheduling and targeted surface-configuration corrections. It does not meet full acceptance: major responsibility boundaries remain, Detekt reports 331 findings, negative architecture fixtures are absent, deterministic equivalence is incomplete, and graphical acceptance could not be observed.

## Source revisions

- Baseline revision: `89e7e331c189f3093d921a32545540a62130be00`.
- Implementation source commit: recorded after the implementation commit is created.
- Final documentation/package commit: recorded after review deliverables are complete.

The baseline was captured before production changes from a clean working tree. The baseline details and its one-sample limitations are in `baseline.md`.

## What changed

- Added Detekt 2.0.0-alpha.3 with the requested initial complexity/size/nesting/parameter thresholds and integrated it into module `check` tasks. No baselines or broad suppressions were introduced.
- Strengthened `architectureCheck` to inspect direct and resolved JVM/Android production project dependencies, both core compile/runtime classpaths and JAR entries, core source and compiled class symbols, and root layout.
- Extracted camera state/input, desktop composition/bootstrap, CPU mesh scheduling and shader resources from the viewer screen.
- Captured immutable chunk snapshots and terrain surfaces before worker submission; bounded CPU queues and reservations; completion queue backpressure; request deduplication through publication; stale result rejection; candidate GPU admission before retiring the previous LOD.
- Included the protected-feature influence radius in spatial request/content identity and made the normal derivative policy independent of materialization sampling density.
- Moved D-infinity research-only code and its tests out of production source sets.
- Updated `AGENTS.md` and documented architecture ownership, lifecycle, rule coverage and remaining debt.

## Evidence

- Baseline architecture/functional checks passed; pre-refactor baseline: 269 tests (199 ordinary + 70 research), as recorded in `baseline.md`.
- Final recorded test XML: 277 tests across core (179), researchTest (84), rendering (11) and lwjgl3 (3), with 0 failures, 0 errors and 0 skipped.
- `architectureCheck`: PASS after extension; final observed analysis scope 64 core source files and 534 compiled class files.
- Android lint completed. Android debug/release Kotlin compilation was included in the full Gradle invocation with no Android compile error reported.
- After correcting one stale viewer/bootstrap reference, `:lwjgl3:compileKotlin` completed with `architectureCheck` exit code 0; targeted core/rendering/desktop tests reported no failures.
- Detekt findings: core 290, rendering 10, lwjgl3 13, research 18, Android 0. `static-analysis.md` gives all exact diagnostics. Full `check` therefore fails on static analysis; it also encountered and then had corrected the bootstrap compile issue.
- The bounded post-refactor benchmark uses the same workload configuration and sample count as baseline. Its exact-revision run and paired measurements are documented in `performance-comparison.md`.
- Graphical viewer process launched but no native viewer window could be observed through the available UI inventory. It was stopped; graphics acceptance is NOT_RUN.
- No dedicated negative architecture fixtures or complete deterministic-output corpus were run.

## Decomposition and remaining risk

`TerrainViewerScreen` is still 410 lines and Detekt flags it as a large class. It still owns GPU allocation/upload/disposal, cache/budget policy, terrain drawing, diagnostics and HUD. `ChunkStreamingManager`, `SpatialTerrainContract` and the listed computational hotspots retain mixed responsibilities. `RegionalTerrainGenerator.generate` remains a large coupled algorithm; no numerical extraction was attempted without the requested characterization corpus. These are unresolved criteria, not accepted exceptions.

The CPU scheduling fix is backed by bounded queue, deduplication and reservation tests. The GPU lifecycle lacks deterministic tests for upload failure, LOD oscillation, movement stress, disposal during a pending build, and eventual disposal under saturation. No full post-change mesh performance baseline exists. See `renderer-resource-lifecycle.md`, `threading-model.md`, `regional-generator-refactoring.md`, and `determinism-verification.md`.

## Reproduction

Commands and measured outcomes are listed in `quality-gates.md` and `performance-comparison.md`. Historical qualification verdicts and physical-source semantics remain unchanged.
