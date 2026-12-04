# Phase 3B.4a.2 — final review checkpoint

## Verdict

PHASE_3B4A2_RENDERER_PARTIALLY_ACCEPTED

The renderer now has an independent GPU resource owner, graphics adapter, terrain renderer components, and a dedicated CPU mesh lifecycle. The screen was reduced from 410 to 218 lines. The phase remains partially accepted because renderer-specific dependency checks and negative fixtures, full R01–R18 lifecycle coverage, paired performance measurements, and graphical acceptance are still missing.

## Revisions

- Baseline: d2d43a809760b3202f8097cddaf4ed2fca02d640 (actual recorded baseline; the prompt reference revision differs).
- Implementation commits: 2773efc5995d731f9e1e8a0aad0422e35cb2db5e and 79285a04a9bf2ded48dec95e258ec7ee3e93c03a on codex/phase3b4a2-renderer-lifecycle.
- Earlier partial checkpoint: c0b9d6adb3ae2af65a3897b0a073f8fece9f89af.

## Implemented

- LibGDX mesh allocation/upload is in LibGdxTerrainGpuDevice; the desktop screen does not construct or dispose terrain Mesh instances.
- TerrainGpuResourceManager owns residency, disposal, admission and pre-allocation reservations for resident plus candidate count and estimated bytes.
- TerrainMeshLifecycle owns request epochs, desired LOD requests, CPU completion reconciliation, deduplication coordination, bounded upload attempts, retries and deferred queue progression.
- TerrainRenderer, TerrainOverlayRenderer, TerrainSurfaceRegistry, TerrainHudFormatter and immutable TerrainViewerConfig separate drawing, overlays, surface access, presentation formatting and settings.
- Bootstrap late results are closed after disposal; deterministic latch tests cover delayed success, late completion after close and initialization failure.
- CPU worker inputs capture immutable snapshots and surfaces; late scheduler publication after close is rejected.
- Mesh assembly helpers were extracted without changing deterministic traversal or canonical terrain semantics.
- Permanent architecture governance is in AGENTS.md.

## Verification

- Rendering tests: 17 passed.
- Desktop tests: 8 passed, including three bootstrap lifecycle tests.
- Final focused command for rendering tests, desktop tests, architectureCheck and Android compile completed successfully. Architecture output confirmed ARCH-002/016/017, ARCH-019 and ARCH-022. Android tooling emitted an SDK XML version warning.
- Scoped Detekt reports no findings in the terrain renderer or viewer components. It still fails on seven existing findings in rendering MenuScreen/TileResolver and four in the separate desktop StreamingDiagnosticLauncher.
- Required architectureCheck check was also run. Architecture checks passed; check stops at core Detekt with 290 existing findings.
- git diff --check passed before each implementation commit.
- The compact archive was verified with unzip -t; the previous archive was preserved as rpg-architecture-phase3b4a2-compact-r1.zip.

## Remaining acceptance gaps

Renderer-specific JVM dependency analysis and executable negative fixtures are not implemented. Bootstrap observer movement and multiple-update race combinations are not tested end to end. Full R01–R18 lifecycle coverage and explicit no-starvation progress tests are incomplete. No comparable five-sample performance run or graphical smoke test/screenshots were captured. The requested launch command was attempted, but the Mac was locked; GLFW failed at glfwGetMonitorPos with a null monitor before a viewer window could be observed. See acceptance-matrix.md, remaining-debt.md and reproduction.md.

GPU byte values are estimates, not measured driver memory. No geographic generation, hydrology, collision, or qualification semantics were changed. This renderer verdict does not imply repository-wide architecture acceptance.

After this subsystem is accepted, the recommended next phase is Phase 3B.4a.3 — Streaming and Spatial Contract Responsibility Decomposition. Do not start it as part of this phase.
