# Renderer architecture after checkpoint

- Desktop `TerrainViewerScreen` is 354 lines (baseline 410). It coordinates startup/input/frame work but still owns CPU request epochs, request maps, upload queue progression and several telemetry values; decomposition is incomplete.
- `TerrainGpuResourceManager<R>` is renderer-framework-free and is the authoritative owner of resident GPU handles, admission reservations, retirement and disposal.
- `LibGdxTerrainGpuDevice` confines LibGDX Mesh creation, vertex/index upload and partial-failure cleanup to the desktop adapter.
- `TerrainRenderer` consumes admitted resource views and owns terrain draw submission and visibility/frustum calculations.
- `TerrainOverlayRenderer` owns diagnostic geometry; `TerrainSurfaceRegistry` owns per-snapshot surface lookup; `TerrainHudFormatter` owns line formatting.
- `TerrainViewerConfig` is immutable and feeds bootstrap, world spatial dimensions, queue and budget settings.
- `CpuTerrainMeshScheduler` stays in rendering without desktop application dependencies, captures immutable snapshot/surface inputs and rejects late publication after close.
- `TerrainMeshBuilder` topology assembly is split into helpers while deterministic traversal and arithmetic are preserved.

Remaining scoped architecture tests and dependency negative fixtures are not implemented. Existing `architectureCheck` provides module/classpath checks for the wider repository, not the full renderer ownership contract.
