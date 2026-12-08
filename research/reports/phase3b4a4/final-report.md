# Phase 3B.4a.4 — partial report

## Revisions

- Source baseline: `f5887cca3aa7c86e96630eb79cecc82b9da4e10a`.
- Streaming correction commit: `0fd0af9`.
- Phase implementation revision: `b47918013c3dcfd1fcf7828262919be635c7f003`.
- The Phase implementation commit includes the characterization test, extracted stage, scheduler helper cleanup, updated governance, and canonical reports.

## Implemented and verified

- Snapshot estimates include active, restricted, cached and completion-owned objects with identity deduplication; reservations are included separately.
- Temporary capacity misses defer required work; consumer removal triggers immediate reconciliation/retry. Estimates larger than budget are separately reported as inadmissible.
- Shutdown releases resident/cache/completion ownership without a later update. A running task retains reservation ownership until actual termination and cannot publish after close.
- Snapshot no longer retains its construction record after detaching published arrays.
- Added a real seed 24301 regional fingerprint before extraction and pinned its exact digest. Extracted `RegionalElevationFieldBuilder`; the digest remained identical.
- Added persistent governance rules in `AGENTS.md` and the architecture overview.

## Verification

- Full core functional suite: 190/190 PASS on final source.
- Focused streaming suite: 23/23 PASS; snapshot/spatial suite: 10/10 PASS.
- Rendering suite: 29/29 PASS; desktop suite: 30/30 PASS; Android `compileDebugKotlin`: PASS (SDK XML v4 compatibility warning).
- Characterization gate: 1/1 PASS; exact digest `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd`, region `0,0`, status `PASS`.
- `./gradlew architectureCheck`: PASS.
- `./gradlew :core:detektMain`: FAIL with 132 findings; `./gradlew :core:detekt`: FAIL with 277 findings; final `./gradlew check`: FAIL at `:core:detekt` with 277 findings, before downstream test tasks.
- `git diff --check`: PASS at last check.
- Performance comparison and allocation profiling: NOT RUN.

## Acceptance

`PHASE_3B4A4_COMPUTATIONAL_ARCHITECTURE_PARTIALLY_ACCEPTED`.

The principal generator remains monolithic and the global/regional hydrology hotspots have not been decomposed. The characterization corpus is one region, not G01–G10/H01–H24. Materialization profiles remain identity labels at one configured resolution. No performance comparison, automatic geography/hydrology architecture scope, or new geography/hydrology negative fixture was produced. A compact partial evidence ZIP and the five requested report exports were created and checksum-validated. Historical physical qualification restrictions and the Phase 3B.4a.3 verdict remain unchanged.

Next: extend the real-provider characterization corpus, extract one cohesive source-allocation or result-assembly boundary at a time, then address the generator's coupled routing/lake stages. Recommend **Phase 3B.4a.5 — Final Architecture Qualification and Repository Quality Gate Completion** only after this phase's remaining acceptance blockers are resolved; do not begin vegetation work.
