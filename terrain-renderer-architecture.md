# Phase 3B.2 Terrain Renderer Architecture

The opt-in desktop viewer consumes `ChunkStreamingManager` lifecycle snapshots and keeps the layers separate:

```text
regional provider → immutable geographic chunk → CPU TerrainMeshData → bounded upload queue → LibGDX Mesh → viewer draw/cull
```

`TerrainMeshBuilder` is renderer-independent. A single daemon worker builds CPU meshes. The graphics thread creates, replaces, draws, and disposes LibGDX `Mesh` objects. Requests are deduplicated by chunk, source fingerprint, and Render LOD; a late result is discarded when it no longer matches the current active request. Resident meshes are capped at 128, CPU builds/uploads are bounded, uploads are capped at two per frame and a nominal 2 ms frame budget. Individual driver calls can exceed that target.

The camera-relative origin is the camera focus in canonical Double meters. Chunk-local Float vertices are translated by `(chunk origin - focus)` only at draw time; origin movement does not affect geographic identity. Culling uses translated chunk bounds against the camera frustum. Restricted chunks are tinted violet and outlined. The viewer reports FPS, bounded frame median/P95, active/prefetch/queue counts, LOD counts, mesh build/upload timings, culling, draw calls, and estimated mesh buffer bytes.

Render LOD thresholds are 900 m and 2,500 m with a 10% hysteresis band. LOD only changes CPU/GPU representation and does not change `ChunkKey` or request geographic generation. Boundary transition fans preserve canonical edge sample polylines across LODs; the CPU contract is tested, while visual GPU seam acceptance remains unverified. The viewer draws canonical crossing markers and lake footprint outlines where source snapshots provide them; these remain diagnostic and do not imply route, shoreline, or bathymetry qualification.
