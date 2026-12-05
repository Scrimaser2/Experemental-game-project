# Phase 3B.4a.2 — final review checkpoint

## Verdict

PHASE_3B4A2_RENDERER_PARTIALLY_ACCEPTED

The renderer now has an independent GPU resource owner, graphics adapter, terrain renderer components, and a dedicated CPU mesh lifecycle. The screen is 235 lines, with GPU ownership, frame telemetry, HUD graphics/presentation, composition and spatial-interest policy extracted; it still exceeds the advisory 50–100 line target because it assembles frame state and coordinates camera/streaming updates. The phase remains partially accepted because direct complete graphical interaction and several low-level fault categories remain unverified. Paired CPU measurements include 30 samples per metric across two sessions; no material timing slowdown reproduced. Mesh allocation medians rose 2.6–6.3% and remain a modest unresolved increase. A follow-up isolated GPU admission comparison found no material regression against the pre-fix lifecycle owner.

## Revisions

- Baseline: d2d43a809760b3202f8097cddaf4ed2fca02d640 (actual recorded baseline; the prompt reference revision differs).
- Implementation history includes commits 2773efc, 79285a0, 7955396, 743b520, b91cf92, 3069ccb, 65805f5, 0718156, 36aada1 and the final follow-up commit recorded by manifest.json.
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

- Rendering tests: 25 passed.
- Desktop tests: 24 passed, including bounded telemetry history and end-to-end delayed-bootstrap stationary loading, fatal/vertex/index failure cleanup, deterministic high-frequency observer movement, runtime replacement, fair admission, persistent failure history across deactivate/reactivate, late completion, LOD/teleport, and alternate spatial config.
- Final focused command `gradle :rendering:test :lwjgl3:test :lwjgl3:terrainRendererArchitectureCheck architectureCheck :android:compileDebugKotlin` completed successfully (rendering 25 tests, desktop 24 tests; Android SDK XML compatibility warning). Architecture output confirmed ARCH-002/016/017, ARCH-019 and ARCH-022. Android tooling emitted an SDK XML version warning.
- Scoped Detekt reports no findings in the terrain renderer, viewer components, or benchmark runner. It still fails on seven existing findings in rendering MenuScreen/TileResolver, four in the separate desktop StreamingDiagnosticLauncher, and 18 in research TerrainAtlasGenerator/TerrainAssetDiagnostics.
- Required `./gradlew architectureCheck` and `./gradlew check` were run on the final source state. Architecture checks passed; `check` stops at core Detekt with 290 existing findings.
- git diff --check passed before each implementation commit.
- The compact archive and separate report exports are refreshed for this checkpoint; previous archives are preserved by revision suffix.

## Remaining acceptance gaps

A renderer-scoped jdeps gate and executable Mesh and two-node cycle negative fixtures pass; its cycle analysis covers the explicit production class graph. Stationary bootstrap publication is tested end to end; late-bootstrap and high-frequency movement have separate deterministic coverage, while interleavings outside the named deterministic scenarios remain untested. All R01–R18 scenarios have deterministic coverage in the lifecycle matrix, including failed-disposal allocation lockout, full-budget replacement defer, persistent failure history through deactivation, fatal/vertex/index cleanup, end-to-end stationarity and runtime replacement. Two paired sessions were captured, totaling 30 CPU samples per metric; results and dispersion are in performance-comparison.md and raw CSVs. The repeated paired run did not reproduce the earlier FAR mesh or scheduler-submit slowdown. A repeatable preallocated-key GPU admission comparison uses 15 samples on pre-fix commit 36aada1 and the final working tree: 3,082 ns/op (MAD 114) vs. 3,154 ns/op (MAD 41), both 288 B/op; the 2.3% timing difference is within dispersion. High-water remains 127 resident + 1 reserved and 15,825,408 estimated bytes. Owner-supplied genuine viewer screenshots are included. They show ready terrain, changed coordinates/LOD/altitude, restricted-source rendering, queue/residency budgets, and a teleport/loading frame with one in-flight request. The viewer command remained active and was closed with SIGINT (exit 130). CUA could not bind to the native LWJGL window, so reverse-direction controls and resource teardown at the exact in-flight moment were not independently observed; graphical acceptance remains partial. See acceptance-matrix.md, remaining-debt.md and reproduction.md.

GPU byte values are estimates, not measured driver memory. No geographic generation, hydrology, collision, or qualification semantics were changed. This renderer verdict does not imply repository-wide architecture acceptance.

After this subsystem is accepted, the recommended next phase is Phase 3B.4a.3 — Streaming and Spatial Contract Responsibility Decomposition. Do not start it as part of this phase.
