# Phase 3B.4a.2 — final review checkpoint

## Verdict

PHASE_3B4A2_RENDERER_PARTIALLY_ACCEPTED

The renderer now has an independent GPU resource owner, graphics adapter, terrain renderer components, and a dedicated CPU mesh lifecycle. The screen was reduced from 410 to 213 lines, with composition and spatial-interest policy extracted. The phase remains partially accepted because integrated R02–R18 edge-case coverage and complete graphical acceptance are still incomplete. Paired 15-sample CPU measurements are now available; they are noisy and mixed, with no reliable aggregate speedup or slowdown conclusion.

## Revisions

- Baseline: d2d43a809760b3202f8097cddaf4ed2fca02d640 (actual recorded baseline; the prompt reference revision differs).
- Implementation commits: 2773efc5995d731f9e1e8a0aad0422e35cb2db5e, 79285a04a9bf2ded48dec95e258ec7ee3e93c03a, and 7955396 on codex/phase3b4a2-renderer-lifecycle.
- Earlier partial checkpoint: c0b9d6adb3ae2af65a3897b0a073f8fece9f89af.

## Implemented

- LibGDX mesh allocation/upload is in LibGdxTerrainGpuDevice; the desktop screen does not construct or dispose terrain Mesh instances.
- TerrainGpuResourceManager owns residency, disposal, admission and pre-allocation reservations for resident plus candidate count and estimated bytes.
- TerrainMeshLifecycle owns request epochs, desired LOD requests, CPU completion reconciliation, deduplication coordination, bounded upload attempts, retries and deferred queue progression. It is generic over GPU resource handles and contains no LibGDX dependency.
- TerrainViewerCompositionRoot injects a per-window TerrainViewerSession. SpatialInterestController, TerrainRenderer, TerrainOverlayRenderer, TerrainSurfaceRegistry, TerrainHudFormatter and immutable TerrainViewerConfig separate composition, interest policy, drawing, overlays, surface access, presentation formatting and settings.
- Bootstrap late results are closed after disposal; deterministic latch tests cover delayed success, late completion after close and initialization failure.
- CPU worker inputs capture immutable snapshots and surfaces; late scheduler publication after close is rejected.
- Mesh assembly helpers were extracted without changing deterministic traversal or canonical terrain semantics.
- Permanent architecture governance is in AGENTS.md.

## Verification

- Rendering tests: 20 passed.
- Desktop tests: 15 passed, including the end-to-end delayed-bootstrap stationary-interest test through first active chunk, deterministic high-frequency observer movement, late completion and failure tests, graphics-free lifecycle LOD/teleport tests and non-default spatial-interest tests.
- Final focused command for rendering tests, desktop tests, architectureCheck and Android compile completed successfully (rendering 20 tests, desktop 13 tests; Android SDK XML compatibility warning). Architecture output confirmed ARCH-002/016/017, ARCH-019 and ARCH-022. Android tooling emitted an SDK XML version warning.
- Scoped Detekt reports no findings in the terrain renderer or viewer components. It still fails on seven existing findings in rendering MenuScreen/TileResolver and four in the separate desktop StreamingDiagnosticLauncher.
- Required `./gradlew architectureCheck` and `./gradlew check` were run on the final source state. Architecture checks passed; `check` stops at core Detekt with 290 existing findings.
- git diff --check passed before each implementation commit.
- The compact archive was verified with unzip -t; the previous archive was preserved as rpg-architecture-phase3b4a2-compact-r1.zip.

## Remaining acceptance gaps

A renderer-scoped jdeps gate and executable Mesh negative fixture now pass, but package-cycle enforcement and other negative fixtures remain unimplemented. Stationary bootstrap publication is tested end to end; late-bootstrap and high-frequency movement have separate deterministic coverage, while broader multi-update race combinations remain untested. Integrated R02–R18 lifecycle edge-case coverage and budget-integrated no-starvation tests are incomplete. A paired 15-sample CPU benchmark was captured; results and dispersion are in performance-comparison.md and raw CSVs. The FAR mesh and scheduler-submit medians need another run under quieter conditions. Owner-supplied genuine viewer screenshots are included. They show ready terrain, changed coordinates/LOD/altitude, restricted-source rendering, queue/residency budgets, and a teleport/loading frame with one in-flight request. The viewer command remained active and was closed with SIGINT (exit 130). CUA could not bind to the native LWJGL window, so reverse-direction controls and resource teardown at the exact in-flight moment were not independently observed; graphical acceptance remains partial. See acceptance-matrix.md, remaining-debt.md and reproduction.md.

GPU byte values are estimates, not measured driver memory. No geographic generation, hydrology, collision, or qualification semantics were changed. This renderer verdict does not imply repository-wide architecture acceptance.

After this subsystem is accepted, the recommended next phase is Phase 3B.4a.3 — Streaming and Spatial Contract Responsibility Decomposition. Do not start it as part of this phase.
