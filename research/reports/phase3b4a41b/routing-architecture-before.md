# Regional routing before decomposition

At current-phase baseline `1cda2f3`, `RegionalTerrainGenerator.generate` owned the routing algorithm as local functions. They closed over terrain arrays, source ownership, port maps, terminal arrays, mandatory edges, adaptive-route collections, and mutable conflict/repair scalars.

Principal closures included `findConflictAwarePath`, `tryAdaptiveTransit`, `tryTypedAdaptiveTransit`, `connectPath`, `relocateTransitPort`, `embeddedDestination`, `resolvedTerminal`, parent D8/collapsed-anchor embedding, and a 16-attempt local-source route repair. The closures also built diagnostics and updated transit port objects in the same large method.

The previous report recorded 2,425 physical file lines, 1,483 Detekt LOC for `generate`, cyclomatic complexity 787, cognitive complexity 1,123, and 131 `detektMain` findings. The workspace state was a set of captured mutable arrays/maps rather than an explicitly owned routing boundary.

```mermaid
flowchart TD
  G[RegionalTerrainGenerator.generate] --> S[Conflict-aware search]
  G --> A[Adaptive and typed transit]
  G --> E[Route embedding and mandatory edges]
  G --> P[Port relocation and parent routes]
  G --> T[Terminal reconciliation]
  G --> D[Drainage repair loops]
  S --> M[Captured arrays and maps]
  A --> M
  E --> M
  P --> M
  T --> M
  D --> M
```
