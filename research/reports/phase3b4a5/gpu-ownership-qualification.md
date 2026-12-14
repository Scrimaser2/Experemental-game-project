# GPU ownership qualification (ARCH-013, ARCH-021)

## Ownership model

| Responsibility | Owner |
|---|---|
| Resource admission and reservation | `TerrainGpuResourceManager` (`TerrainGpuResourceAccess`) |
| Allocation / upload / replacement / disposal | `TerrainGpuResourceManager` through the `TerrainGpuDevice` adapter |
| Concrete LibGDX device operations | `LibGdxTerrainGpuDevice` |
| Mesh lifecycle and surface registration | `TerrainMeshLifecycle`, `TerrainSurfaceRegistry` |
| Composition | `TerrainViewerCompositionRoot` (graphics thread asserted) |
| CPU-side scheduling | `CpuTerrainMeshScheduler` (rendering module, no lwjgl3 or GDX reference) |

The screen receives GPU services from the composition root; the renderer architecture gate proves
`TerrainViewerScreen` bytecode references neither LibGDX `Mesh` nor `TerrainGpuResourceManager` /
`LibGdxTerrainGpuDevice`.

## Executable evidence

| Test | Scope |
|---|---|
| `rendering/.../TerrainGpuResourceManagerTest` | admission, candidate allocation, replacement overlap, residency, accounting, disposal, rejection and late completion with a fake device |
| `lwjgl3/.../TerrainMeshLifecycleTest` | mesh lifecycle policy without a GL context |
| `rendering/.../CpuTerrainMeshSchedulerTest` | bounded scheduling and generation isolation |
| `:lwjgl3:terrainRendererArchitectureCheck` | compiled ownership boundaries plus Mesh negative fixture |

## Limits

Fake-device tests prove policy, not graphics-driver execution. No real GL context was created in
this phase, and no driver-level allocation/upload/disposal behavior is claimed. Thread affinity is
asserted at the composition root and by the renderer gate's compiled analysis, not by a runtime
thread capture during actual GL calls.
