# Computational stage graph

```mermaid
flowchart TD
  R[RegionalTerrainGenerator.generate] --> E[RegionalElevationFieldBuilder]
  R --> B[RegionalBoundaryPreparation]
  B --> M[Parent/child anchor mapping in generator]
  M --> S[RegionalSourceAllocation]
  S --> P[Lake footprint and adaptive/transit routing still coordinated in generator]
  P --> D[RegionalDrainageResolver]
  D --> H[Lake spillway/shoreline orchestration still coordinated in generator]
  H --> G[RegionalLakeGraphAssembly]
  D --> W[RegionalWaterAccounting]
  G --> Q[RegionalQualification]
  W --> Q
  Q --> A[RegionalSnapshotAssembler]
```

Ordering is a dependency graph, not a claim that routing and lake work form independent linear stages. Adaptive retries mutate route ownership and terminal relationships before drainage; lake spillway/shoreline validation consumes the resolved drainage and physical inventory.
