# Phase 3B.4a.2 — final report (partial implementation)

## Verdict

`PHASE_3B4A2_RENDERER_PARTIALLY_ACCEPTED`

This verdict covers only the completed bootstrap interest-publication correction and CPU mesh scheduler late-publication correction. The broader renderer subsystem does not meet the phase acceptance criteria yet.

## Implementation commit

`c0b9d6adb3ae2af65a3897b0a073f8fece9f89af` on branch `codex/phase3b4a2-renderer-lifecycle` (partial checkpoint; renderer phase remains partially accepted).

## Baseline

- Exact source revision before changes: `d2d43a809760b3202f8097cddaf4ed2fca02d640`.
- The prompt's reference revision was `82fca66c1e72f596e8a1d10b4e6b30cdecc9e198`; it was not the actual HEAD.
- Baseline working tree was clean.
- Baseline `TerrainViewerLauncher.kt`: 410 lines; GPU resource ownership and broad rendering responsibilities were screen-owned.
- Baseline rendering Detekt: 10 findings, task failed. Baseline full functional test-only run did not complete before production edits; prior Phase 3B.4a.1 evidence is separate.

## Changes

- Added `InterestPublicationTracker`, which stores a chunk only after a successful submission callback. Runtime activation resets the tracker and immediately republishes current observer interest. This fixes stationary startup after delayed bootstrap.
- Changed `CpuTerrainMeshScheduler` completion handoff from an unconditional blocking `put` to bounded back-pressure that checks closure before queue publication. A non-interruptible builder completing after close cannot republish into the closed scheduler.
- Added observable/awaitable worker termination API.
- Added focused tests for delayed/stationary interest, retry after failed submission/runtime replacement, and late CPU completion after close.
- Updated `AGENTS.md` with renderer ownership, admission, deduplication, bounded-queue, and LOD governance.

## Verification

- Scoped functional tests passed: rendering 12/12 (`WorldDiagnosticsTest`, scheduler 4, mesh builder 6, shader 1) and desktop 5/5 (interest tracker 2, camera policy 1, camera controller 2).
- Required `architectureCheck check` invocation emitted passing architecture evidence for ARCH-002/016/017, ARCH-019, and ARCH-022. Repository rule matrix still contains the documented partial/not-enforced statuses.
- `check` failed at `:core:detekt` with 290 existing findings; it did not complete downstream checks.
- Baseline scoped rendering Detekt remains at 10 known findings; desktop Detekt reports 13 baseline findings. Renderer Detekt was re-run separately and its result is recorded in `static-analysis.md`.
- `./gradlew :android:compileDebugKotlin --no-parallel --max-workers=1` passed. No graphical run, performance comparison, or screenshot evidence was available.

## Acceptance limits

The screen is still approximately 410 lines and retains GPU allocation, upload, disposal, cache and budget ownership. Temporary LOD overlap is not reserved against count/byte limits. Transactional replacement, upload recovery, queue fairness, renderer extraction, R01–R18 lifecycle coverage, dependency-analysis negative fixtures, renderer-specific Detekt cleanup, comparative performance measurement, and the complete exported review package remain outstanding.

No geographic or hydrology implementation was changed. No claim is made that repository-wide architecture acceptance has been achieved.

## Recommended next phase

After completing this subsystem, proceed to **Phase 3B.4a.3 — Streaming and Spatial Contract Responsibility Decomposition**. It is not implemented here.
