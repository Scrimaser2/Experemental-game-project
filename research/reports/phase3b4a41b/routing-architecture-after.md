# Regional routing after decomposition

`RegionalTerrainGenerator.generate` remains the generation orchestrator. Once authoritative child destinations have been established, it creates `RegionalRoutingInput`, adopts the mutable routing state into `RegionalRoutingWorkspace`, and invokes the extracted components in the original sequence.

```mermaid
flowchart TD
  G[RegionalTerrainGenerator.generate] --> I[RegionalRoutingInput]
  G --> W[RegionalRoutingWorkspace]
  I --> C[TransitRoutingCoordinator]
  W --> C
  C --> TS[TransitSegmentRouter]
  TS --> A[AdaptiveTransitResolver]
  TS --> TA[TypedTransitResolver]
  TS --> R[TransitPortRelocator]
  TS --> E[RouteEmbedder]
  E --> F[IncomingPortConnector]
  C --> P[ParentRouteEmbedder]
  P --> CA[CollapsedAnchorEmbedder]
  W --> D[DrainageRepairCoordinator]
  D --> T[ResolvedTerminalResolver]
  G --> Q[Existing accounting, validation and snapshot assembly]
```

Search and routing remain synchronous and deterministic. The generation thread owns the workspace. Large arrays are adopted by reference; route mutations are applied in the same order as before. Per-stage result records carry routing conflict/status and drainage repair results without introducing a universal generation context.

Extracted implementation files are included under `source/candidate/core/src/main/kotlin/com/dungeonMaster/geography/regionalstage/`. `RegionalTerrainGenerator.kt` no longer defines the principal adaptive, transit, route embedding, port relocation, parent routing, or repair algorithms.
