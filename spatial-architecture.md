# Phase 3A.4d Spatial Architecture

```mermaid
flowchart TD
  W[CachedRegionalTerrainProvider] --> L[L1SpatialContract]
  L -->|absolute meter position| S[Nearest L1 cell-center elevation]
  L -->|source region| C[Component capability + qualification]
  L --> F[Canonical water crossing IDs]
  L --> G[ExperimentalChunkGenerator]
  G --> I[Stable spatial identity]
  G --> R[Content revision + fingerprint]
  G --> X[Immutable ExperimentalChunkSnapshot]
```

The provider remains authoritative and bounded. The adapter does not generate terrain, route water, or hide incomplete regional qualification. Chunk snapshots contain data only; renderer, collision, navigation, persistence, and simulation state are outside this phase.

## Implemented

- `L1SpatialContract` maps positions to the existing `RegionId`, exposes elevation and component qualification, and reuses the supplied provider.
- `ExperimentalChunkGenerator` materializes bounded chunks on demand at configurable dimensions and sampling spacing (250 m defaults).
- Chunk identity is stable for world/configuration/schema/location. Content revision fingerprints the sampled values and feature identities.
- Elevation arrays are copy-returning, and source qualification is carried into each chunk.

## Limits

The experimental sample operator is nearest L1 cell center, with lower-index tie behavior. It does not interpolate, stitch, or smooth. Canonical river features currently expose physical regional crossing identities only. Lake footprints are marked unsupported for gameplay; shoreline and bathymetry remain explicitly unsupported. These outputs do not establish global qualification.
