# Renderer architecture before

At baseline revision `d2d43a809760b3202f8097cddaf4ed2fca02d640`, `TerrainViewerLauncher.kt` contained a 410-line `TerrainViewerScreen`. The screen coordinated bootstrap, camera/input, spatial interest, CPU mesh scheduling, surface lookup, GPU allocation/upload/disposal and budget checks, terrain rendering, overlays, HUD formatting, and rolling frame metrics.

GPU `Mesh` objects and their estimated byte/count accounting lived in screen-owned collections. GPU creation happened before old LOD disposal, while admission accounting subtracted the old resource before allocation, so it did not include temporary overlap. Initial interest identity was stored before checking whether the runtime manager existed, allowing the bootstrap-time initial interest to be skipped.

`CpuTerrainMeshScheduler` used a bounded worker and completion queue and held immutable snapshot/surface arguments. Its worker could block publishing via `put`; `close()` interrupted the worker and cleared completion/outstanding state, but a builder ignoring interruption could finish later and attempt queue publication.
