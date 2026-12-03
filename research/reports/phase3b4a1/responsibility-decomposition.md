# Responsibility decomposition and SOLID audit

Line counts below are from the current working tree. Counts indicate review scope; they are not by themselves proof of an SRP violation.

| Component | Current lines | Responsibility finding | Phase outcome |
|---|---:|---|---|
| `RegionalTerrainGenerator.kt` | 2611 | One `generate` method spans regional sampling, physical source allocation, boundary/transit mapping, lake and shoreline preparation, graph/routing construction, hydrology and physical ledger verification/result assembly. It owns mutable primitive arrays and ordered maps consumed by later stages. | Not decomposed. Exact algorithmic coupling and behavior-preservation risk are documented in `regional-generator-refactoring.md`. |
| `ConservativeRegionPartitioner.kt` | 753 | Partition construction, physical transfer allocation and invariant validation coexist. | Inspected by static analyzer; no extraction performed. |
| `EffectiveHydrology.kt` | 700 | Graph representation, construction and graph validation/traversal are colocated. | Inspected by static analyzer; no extraction performed. |
| `RegionalLakeShoreline.kt` | 591 | Shoreline footprint, bathymetry and geometry operations are colocated. | Inspected by static analyzer; no extraction performed. |
| `SpatialTerrainContract.kt` | 596 | Spatial identities, canonical coordinate/grid semantics, provider contracts, halo selection, snapshot construction and fingerprinting share a file. | Halo configuration was corrected; broader decomposition deferred. |
| `HydrologyResolver.kt` | 495 | Resolution orchestration and depression, basin, lake and river-network stages share a class. | Inspected by static analyzer; no extraction performed. |
| `AdaptiveRegionalRefinement.kt` | 468 | Candidate selection, route construction/conditioning and geometry assembly are combined. | Inspected by static analyzer; no extraction performed. |
| `ChunkStreaming.kt` | 399 | Interest reconciliation, admission/prioritization, queue/in-flight state, lifecycle publication, cache and telemetry remain coordinated in `ChunkStreamingManager`. | Request identity now includes constraint radius; manager not decomposed. |
| `GameplayTerrainSurface.kt` | 287 | Canonical reconstruction and height/normal/classification query operations remain cohesive in one surface type. | Normal semantics and halo consistency corrected; surface provider/lifecycle decomposition deferred. |
| `TerrainViewerLauncher.kt` | 410 | Screen still owns GPU resource residency, upload budget, drawing, overlays, telemetry and disposal. | Camera, input, bootstrap, shaders and CPU scheduling extracted; screen remains a confirmed God Object. |

The structural changes favor separate ownership for concurrency and resource boundaries that could be changed without moving numerical loops. No claim is made that class size, naming, or module relocation alone establishes SOLID compliance.
