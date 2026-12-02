# Phase 3B.1 Streaming Architecture

```text
Camera / synthetic sources
        │ SpatialInterest
        ▼
ChunkStreamingManager (serialized lifecycle coordinator)
   ├── bounded priority queue (active, priority, distance, stable key)
   ├── L2 inactive snapshot LRU
   └── one bounded worker ──► ExperimentalChunkGenerator
                                  │
                                  ▼
                          L1SpatialContract
                                  │
                                  ▼
                    CachedRegionalTerrainProvider
```

The manager is renderer independent. The LibGDX screen owns camera controls and graphics objects, and feeds the same manager used by tests. L1 continues to own the shared regional generation context and cache. L2 stores immutable `ExperimentalChunkSnapshot` instances under materialization request keys. Render LOD and simulation state are outside this lifecycle.

## Identity

A request key contains canonical provider world/configuration identity plus an authoritative fingerprint of provider seed/configuration and L1 bounds, physical partition, chunk coordinate, sample spacing, spatial contract revision, generation revision, and requested profile. The snapshot's `ChunkSpatialIdentity` retains physical location and partition semantics; sampling spacing remains separate. Generated `ChunkContentRevision.fingerprint` is checked after materialization, never used as the initial cache key. Profiles are isolated in request/cache keys, although this phase uses one generator configuration.

## Qualification

Materialized snapshots retain source region statuses and component capabilities. `PASS` results are labeled `EXPERIMENTAL_BASELINE_ONLY`; unsupported or unsatisfied results are shown as `RESTRICTED` and cannot become gameplay-qualified. River crossing records remain canonical points with unqualified route continuity. Lake shoreline and bathymetry remain unsupported.
