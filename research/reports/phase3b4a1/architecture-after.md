# Architecture after implementation

## Physical dependency graph

```mermaid
graph TD
  core[core: domain, geography, spatial, runtime]
  rendering[rendering: graphical adapters and CPU mesh work]
  desktop[lwjgl3: desktop adapter and viewer composition]
  android[android: Android adapter]
  research[research: research runners and diagnostics]
  rendering --> core
  desktop --> rendering
  desktop --> core
  android --> rendering
  android --> core
  research --> rendering
  research --> core
```

`architectureCheck` now checks direct and resolved project components on JVM and Android production compile/runtime configurations. It also checks core source references, compiled core class symbols, dependency artifacts and JAR entries for GDX/LWJGL, plus the root allowlist. Its final observed scope was 64 core source files and 534 compiled classes. It does not create a full logical package graph. Detailed results are in `docs/architecture/rule-matrix.md`.

## Responsibility and ownership changes

- The opt-in desktop viewer now delegates camera state, input mapping, shader resource lookup, CPU mesh work and world/streaming construction to separate types.
- `TerrainViewerBootstrap` creates the regional provider, spatial contract, chunk generator, streaming manager, and CPU mesh scheduler. `TerrainViewerRuntime` owns shutdown of streaming and mesh work.
- `CpuTerrainMeshScheduler` captures the snapshot and surface before worker submission, deduplicates until explicit release, bounds worker/completion queues and outstanding CPU memory reservation, and applies worker backpressure when its completion queue is full.
- Shared constraint influence radius participates in chunk request/content identity. A surface rejects a chunk whose captured halo is smaller than the surface's configured attenuation radius.
- Canonical normal derivative step is independent of materialization sampling spacing.
- D-infinity routers used only by research were moved out of production main source into the isolated core research source set.
- Shader text is stored in the rendering module's resources.

## Unresolved boundaries

`TerrainViewerScreen` still owns GPU Mesh allocation/upload/disposal, LOD residency and budget policy, terrain drawing, diagnostic overlays, HUD assembly, and telemetry. It remains a large coordinator and Detekt reports it above the 300-line class threshold. `ChunkStreamingManager` remains a combined lifecycle and policy component. `SpatialTerrainContract` remains a 596-line file. `RegionalTerrainGenerator.generate` remains one large staged algorithm. These do not meet the mandatory full-decomposition criteria.

## Quality and behavioral evidence

- Baseline revision: `89e7e331c189f3093d921a32545540a62130be00`.
- Focused surface, scheduler, shader-resource, camera and module-boundary checks passed during implementation; final full-suite results are recorded in the phase final report.
- Detekt is integrated into `check`; current existing findings cause the static analysis task to fail. No baseline file is created to hide findings.
- No post-refactoring performance run, headless isolated process, or graphical viewer acceptance is recorded yet.
- The evidence supports partial acceptance only.
