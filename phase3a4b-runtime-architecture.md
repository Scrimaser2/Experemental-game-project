# Phase 3A.4b runtime execution architecture

The new provider composes the existing L1 generator; it does not duplicate it. Canonical world construction and contract preparation are amortized for requests made through one provider instance.

```mermaid
flowchart TD
  A[Canonical seed + HydrologyConfig] --> B[WorldModelGenerator]
  B --> C[Conservative hydrology resolution]
  C --> D[Effective graph + physical inventory]
  D --> E[Regional partition]
  E --> F[Spatial contract index + graph identity]
  F --> G[CachedRegionalTerrainProvider]
  G -->|cache hit| H[RegionalTerrainSnapshot]
  G -->|cache miss| I[RegionalTerrainGenerator.generate]
  I --> J[Regional status + physical measurements]
  J --> K[Bounded LRU]
  K --> H
  J -. validation requested .-> L[Research qualification / fingerprints]
  L -. explicit export mode .-> M[SUMMARY / DIAGNOSTIC / FULL writer]
  L -. optional only .-> N[Visualization and research artifacts]
```

## Execution categories

| Category | Operations | Ordinary provider request |
|---|---|---|
| A. Canonical world initialization | `WorldModelGenerator.generate(seed, config)` | Once when the provider is created |
| B. Regional contract preparation | Conservative hydrology, effective graph, source inventory, partition, spatial contract projection, graph identity | Once when the provider is created |
| C. Actual regional generation | Existing `RegionalTerrainGenerator.generate`, with the prepared spatial contracts and graph identity | On a cache miss |
| D. Runtime validation and status | Existing regional constraints and explicit result status; snapshot exposes scope and incomplete components | Runs as part of generation; unsupported statuses are returned |
| E. Research validation | Full-state/component fingerprints, cross-order checks, independent lake/cascade qualification and replay | Not automatically run by the provider |
| F. Research rendering/export | Maps, per-cell evidence, streamed compressed research output | Explicit research workflow only |

## Provider contract

`RegionalTerrainProvider` exposes `getRegion`, `getRegionAsync`, `invalidate`, `clearRegionCache`, and aggregate cache statistics. `CachedRegionalTerrainProvider` defaults to 16 km regions, 250 m cells, and 8 result entries. `RegionId` is the stable request coordinate; bounds are resolved from the canonical partition.

The cache key is provider-scoped and includes the seed, map size, generation configs, region dimensions/resolution, algorithm version, authoritative graph identity, and requested region. There is no global mutable cache. Shared authoritative inputs stay private to the provider. A snapshot exposes copy-returning array accessors and a detached result-copy method so consumers cannot mutate retained regional state.

The asynchronous method uses `CompletableFuture` as an integration boundary. Misses are serialized on the provider lock; concurrent parallel generation is not implemented. Dependency-region generation is not triggered by ordinary access: one unique provider miss generates the requested region only.

## Instrumented regional stages

Aggregated, optional timers record terrain refinement, spatial contract lookup/projection, lake footprint allocation, 4× overlay sampling, route embedding, base drainage and conditioning, shoreline/bathymetry, water accounting, and runtime validation. Timings are accumulated by stage; no per-cell timing events are retained. The focused benchmark also times world, hydrology, graph/inventory, partition, spatial projection, graph identity, provider initialization, and neighboring requests.

## Reproduction

```sh
./gradlew :core:terrainPhase3A4bRuntimeBenchmark
./gradlew :core:test --tests com.dungeonMaster.terrainresearch.RuntimeRegionalTerrainProviderTest --tests com.dungeonMaster.terrainresearch.ResearchArtifactExportTest
./gradlew :core:test
```

The benchmark writes compact files to `core/build/terrain-research/phase3a4b-runtime/`. Defaults use SUMMARY mode. DIAGNOSTIC can use `-Dterrain.research.export=DIAGNOSTIC -Dterrain.research.selection=adaptive-routing`; FULL requires both `-Dterrain.research.export=FULL` and `-Dterrain.research.fullBudgetBytes=<bytes>` passed to the JavaExec task.
