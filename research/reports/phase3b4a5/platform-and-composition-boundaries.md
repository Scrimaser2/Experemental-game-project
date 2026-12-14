# Platform and composition boundaries

## Composition roots (measured)

| Root | Constructs | Thread |
|---|---|---|
| `TerrainViewerCompositionRoot.create` | `TerrainSurfaceRegistry`, camera controller, `TerrainGpuResourceManager` with `LibGdxTerrainGpuDevice` and `TerrainGpuBudget`, `TerrainRenderer`, `TerrainMeshLifecycle`, `SpatialInterestController`, `PerspectiveCamera` | asserts graphics thread for GPU lifecycle |
| `TerrainViewerBootstrap` | world provider, regional provider, scheduler and streaming owner | bootstrap |
| `StreamingDiagnosticLauncher` (diagnostic only) | seed-24301 provider, L1 contract, experimental chunk generator, streaming manager | background bootstrap thread guarded by `disposed` |

The composition root is a genuine replacement boundary: the GPU manager receives a device adapter
and an admission policy instead of constructing LibGDX resources itself. No universal DI container
was introduced, and ordinary domain value creation is not restricted.

## Platform isolation

- Gradle module direction (`architectureCheck`): `core` has no project dependencies; `rendering`,
  `research`, `lwjgl3` and `android` depend only on allowed targets.
- Core compiled bytecode has no GDX/LWJGL/presentation symbols (834 classes scanned).
- The headless qualification proves core production generation runs with no graphics artifact on
  the runtime classpath.
- Renderer `jdeps` scopes prove the terrain screen does not allocate GPU Mesh objects and the CPU
  scheduler is desktop-independent.

## Framework-global access (ARCH-020)

Core has no framework-global access because it has no framework symbols. Platform modules
legitimately use LibGDX globals (`Gdx.*`) inside adapters and screens. There is no narrow,
source-derived allowlist for those call sites, so ARCH-020 remains PARTIAL rather than claiming a
blanket ban or a blanket allowlist.

## GPU ownership (ARCH-013/021)

`TerrainGpuResourceManager` owns admission, allocation, replacement, residency, accounting and
disposal through `TerrainGpuResourceAccess`; `LibGdxTerrainGpuDevice` is the concrete device
adapter. Fake-device policy tests exercise repeated requests, replacement, allocation failure,
admission rejection, disposal, late completion and accounting without initializing graphics.
Actual GL driver behavior is not verified in this phase, and the renderer gate covers the
compiled-ownership part only.
