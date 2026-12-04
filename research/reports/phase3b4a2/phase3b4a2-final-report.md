# Phase 3B.4a.2 — final review checkpoint

## Verdict

`PHASE_3B4A2_RENDERER_PARTIALLY_ACCEPTED`

This checkpoint includes renderer decomposition and a framework-free GPU resource owner, but the strict phase acceptance criteria are not all met. In particular, CPU upload/request state remains coordinated in the 354-line desktop screen; renderer-specific JVM dependency checks and negative fixtures are absent; comparable performance samples and a graphical smoke test were not captured.

## Revisions

- Baseline: `d2d43a809760b3202f8097cddaf4ed2fca02d640` (recorded actual baseline; prompt reference differs).
- Implementation: `2773efc5995d731f9e1e8a0aad0422e35cb2db5e` on `codex/phase3b4a2-renderer-lifecycle`.
- Earlier partial checkpoint: `c0b9d6adb3ae2af65a3897b0a073f8fece9f89af`.

## Implemented

- Extracted LibGDX mesh allocation/upload into `LibGdxTerrainGpuDevice`; the screen contains no terrain `Mesh` construction or disposal.
- Added `TerrainGpuResourceManager` with a graphics-thread guard, count/estimated-byte pre-allocation reservations, replacement overlap accounting, admission outcomes, retry-visible upload failure, bounded residency and idempotent close.
- Added fake-device tests for budget rejection, reservation release, replacement, peak allocation accounting and preserving old geometry after recoverable candidate upload failure.
- Extracted `TerrainRenderer`, `TerrainOverlayRenderer`, `TerrainSurfaceRegistry`, `TerrainHudFormatter`, and immutable `TerrainViewerConfig`.
- Kept worker inputs as snapshot/surface values and preserved scheduler deduplication and closed-publication protection.
- Refactored mesh assembly helpers without changing canonical terrain or LOD semantics.
- Kept initial interest publication tied to successful manager submission and refreshed it after runtime activation.

## Verification

- `:rendering:test`: 17 tests passed.
- `:lwjgl3:test`: 5 tests passed.
- `architectureCheck`: passed its executable ARCH-002/016/017, ARCH-019, and ARCH-022 checks.
- `:rendering:detekt`: fails on 7 existing findings in `MenuScreen.kt` and `generation/TileResolver.kt`; no findings were reported in the terrain renderer changes.
- `:lwjgl3:detekt`: fails on 4 existing findings in the separate `StreamingDiagnosticLauncher.kt`; no findings were reported in terrain viewer application components.
- `architectureCheck check :android:compileDebugKotlin`: architecture checks passed; `check` stopped at `:core:detekt` with 290 existing findings, so the combined invocation did not reach Android compilation. A previous `:android:compileDebugKotlin` run passed before this checkpoint's desktop-only changes.
- `git diff --check`: passed before implementation commit.
- Graphical smoke test and comparative performance run: not performed.

## Limits and next work

The GPU owner uses estimated mesh buffer bytes, not measured driver memory. Full transactional policy, all R01–R18 scenarios, bootstrap race matrix, scoped dependency-cycle enforcement with executable negative fixtures, CPU lifecycle extraction, five-sample performance comparison, and graphical observation remain incomplete. See `acceptance-matrix.md`, `remaining-debt.md`, and `reproduction.md`.

No geographic generation, hydrology, collision, or qualification semantics were changed. This renderer verdict does not imply repository-wide architecture acceptance.

Recommended follow-up after this subsystem is accepted: **Phase 3B.4a.3 — Streaming and Spatial Contract Responsibility Decomposition**. Do not start it as part of this phase.
