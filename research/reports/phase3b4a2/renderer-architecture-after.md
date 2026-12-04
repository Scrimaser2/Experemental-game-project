# Renderer architecture after checkpoint

- TerrainViewerScreen is 213 lines (baseline 410). TerrainViewerCompositionRoot injects one per-window session.
- SpatialInterestController owns successful-interest publication and derives chunk identity from immutable WorldSpatialConfig.
- TerrainMeshLifecycle is generic over resource handles, owns request epochs/LOD requests/CPU completion reconciliation/retries and is free of LibGDX references. FairTerrainUploadQueue owns bounded queue saturation and deferral order.
- TerrainGpuResourceManager is the sole residency/admission/disposal owner. TerrainGpuResourceAccess is the consumer port; LibGdxTerrainGpuDevice confines Mesh allocation and upload to the approved adapter.
- TerrainRenderer consumes admitted views and owns terrain draw/culling. TerrainOverlayRenderer, TerrainSurfaceRegistry, TerrainHudFormatter and TerrainViewerConfig own presentation policies at their boundaries.
- CpuTerrainMeshScheduler captures immutable worker inputs, keeps equivalent requests deduplicated and prevents late publication after close.
- TerrainMeshBuilder uses a file-private index-selection helper to keep the extracted TerrainMeshAssembly dependency one-way and preserve deterministic traversal.

The JDK jdeps gate checks these enumerated bytecode classes for screen ownership, graphics-free policy, scheduler direction, research isolation and acyclicity. Mesh allocation and logical cycle negative fixtures are detected. This does not claim that every repository rule or future unlisted class is analyzed.
