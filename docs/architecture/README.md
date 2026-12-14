# Architecture baseline

## Dependency direction

```mermaid
graph TD
  core[Core: domain, geography, spatial, runtime]
  rendering[Rendering: screens, assets, CPU mesh adapter]
  desktop[lwjgl3: desktop composition root]
  android[android: Android composition root]
  research[Research: visual and asset tools]
  rendering --> core
  desktop --> rendering
  desktop --> core
  android --> rendering
  android --> core
  research --> rendering
  research --> core
```

`core/src/research` is a non-production CPU research source set. Normal core artifacts exclude it. `research` is allowed to depend on runtime and rendering for explicit diagnostics; production modules may not depend on research.

## Ownership

| State/resource | Owner | Access and shutdown |
|---|---|---|
| Canonical world context | `CachedRegionalTerrainProvider` | Immutable after construction; synchronized bounded region cache |
| Chunk lifecycle and queues | `ChunkStreamingManager` | Manager lock serializes lifecycle; bounded worker and queues; `close()` shuts down worker |
| Terrain surface identity | `GameplayTerrainSurface` | Immutable config and source revisions; shared by viewer mesh and terrain queries |
| Camera and input | Desktop viewer adapter | Render thread only |
| GPU assets | Rendering/application layer | Graphics thread creation/disposal |
| Research streams | Explicit research runner | Runner owns files and closes them; gameplay does not export artifacts |

## Spatial and streaming contracts

- Spatial chunk location and materialized content revision are separate identities. Cache keys include world/configuration and source content revision; surface identity also includes its refinement and algorithm configuration. Runtime session and request epoch are transient and never substitute for persistent content identity.
- `WorldCoordinateSystem` is the canonical owner of world extent, region/chunk ownership, grid positions and partial edge geometry. Adapters consume that configuration instead of defining competing dimensions.
- `ExperimentalChunkGenerator` coordinates dependency resolution, regional elevation sampling, feature extraction, qualification, snapshot assembly and fingerprinting. Published snapshots own detached immutable buffers.
- `ChunkStreamingManager` is the authoritative owner of request lifecycle. Candidate selection and interest reconciliation are separate policies; worker tasks publish bounded completion records and cannot mutate lifecycle state directly.
- Multiple consumers share compatible requests and residency budgets. Required interests can activate supported snapshots; prefetch interests cannot. Removing one consumer preserves other consumers' requirements.
- Queues, resident caches and consumer metadata are bounded. Deferred required work is reconsidered on scheduler progress. Shutdown invalidates late results and exposes worker termination separately from shutdown initiation.
- Physical qualification remains explicit. A successfully materialized snapshot can remain restricted and is not thereby approved for gameplay or collision.

The compiled spatial and streaming package scopes are discovered automatically by `architectureCheck`; newly added production classes are included without editing a class allowlist. Behavioral lifecycle requirements remain covered by tests, not inferred from bytecode dependency analysis alone.

## Geographic and hydrologic computation

- Mathematical extraction starts from a reproducible characterization baseline covering canonical identities, numerical fields, and qualification results. Structural changes preserve arithmetic order and physical status.
- Generation orchestration coordinates cohesive stages; mathematical kernels own their algorithms. Primitive arrays remain data-oriented and each large buffer has a named owner and transfer/publication boundary.
- Research evidence collection may consume approved computation contracts but cannot alter authoritative generation. Physical validation stays in runtime and qualification is distinct from successful execution.
- Global generation hydrology owns authoritative basin, source, loss, lake and terminal relationships. The effective graph is a derived spatial representation; constructing or routing it does not redefine physical source ownership.
- Conservative and legacy effective-graph flow policies stay explicit. Graph propagation and independent graph/world/spatial validation remain separate computations.
- Regional partitioning preserves parent-cell and physical transfer identities. Logical lake accounting is kept separate from physical raster crossings and ports.
- Regional drainage topology, conditioning, and accumulation have explicit data contracts. Their failure results retain stage-specific status, arrays, diagnostic text and partial evidence.
- Published hydrology, partition and regional results do not retain active mutable workspaces. Primitive buffers transfer only across a named owner boundary that drops its aliases.
- Historical routing repeatability and lake performance findings remain visible; an owner-approved deferral is not a qualification pass. A structural refactor requires baseline-versus-candidate evidence.
- New geographic and hydrologic production stages must enter compiled architecture discovery automatically. Performance-sensitive stage boundaries are reviewed for allocation and throughput cost.
- Snapshot memory admission estimates all resident ownership classes and pending reservations, deduplicating shared snapshot instances. Capacity deferral remains retryable and is reconsidered when capacity opens.

## Architecture rule coverage

`architectureCheck` checks direct and resolved production project dependencies, core source and compiled framework isolation, and root layout. The rule-by-rule status and missing verification are in [rule-matrix.md](rule-matrix.md). The matrix intentionally distinguishes enforceable checks from tests, manual review, and checks not run.

The Kotlin Detekt plugin is part of each module's `check` lifecycle. Its thresholds and active rules are configured in `detekt.yml`. Existing findings are not automatically regenerated or waived; the current legacy findings are recorded separately in the phase report. Run `./gradlew check --no-parallel --max-workers=1` to execute architecture checks, static analysis, and module test tasks.

## Terrain renderer scoped checks

The desktop module task :lwjgl3:terrainRendererArchitectureCheck uses the JDK jdeps bytecode analyzer. It checks that the terrain screen does not depend on LibGDX Mesh or concrete GPU-owner construction, that CpuTerrainMeshScheduler does not depend on desktop classes, that the framework-free GPU policy and terrain renderer do not cross into prohibited dependencies, and that a compiled negative Mesh fixture is detected. This scoped check does not claim that all internal package cycles or all repository architecture rules are enforced; see the phase 3B.4a.2 report and acceptance matrix.

## Phase roadmap and verification debt

Phase 3B.4a.4.1c.1 has a partial acceptance verdict; its debt register is [research/reports/phase3b4a41c1/remaining-debt.md](../../research/reports/phase3b4a41c1/remaining-debt.md). Phase 3B.4a.4.2 implementation and evidence are in [research/reports/phase3b4a42/](../../research/reports/phase3b4a42/). Its scoped structural and functional verdict, incomplete matrix entries and current performance uncertainty are stated there. Preserve the historical routing verdict `BLOCKED_REPEATABILITY`, lake performance `NOT_PROVEN`, and owner authorization `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`; the authorization is not a performance pass.

The next recommended phase is 3B.4a.5 architecture qualification and static analysis closure. It should address remaining executable rule coverage, package/API boundaries, negative fixtures, deterministic kernel dependency rules, graphics-free headless evidence and inherited Detekt debt. It does not begin here. Phase 3B.4a.6 remains allocation/performance profiling including deferred routing repeatability and lake performance work. Later phases remain 3B.4b.0 gameplay-scale surface verification, 3B.4b vegetation, 3B.4c GPU vegetation, 3B.5 character movement/navigation, Phase 4 settlements and Phase 5 Simulation Core. No CI/CD or later gameplay work is authorized by this roadmap update.
