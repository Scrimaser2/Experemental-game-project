# Architecture dependency graph (measured)

Source revision `1bcf1398add879d5164b49284aa1b6e21ba517f0`. Edges are class references extracted
from compiled core main bytecode with `jdeps -verbose:class -filter:none` over 617 classes
(834 classes including research output are scanned by the root architecture gate). Counts are
distinct class-to-class reference pairs, not call counts.

## Gradle module graph (enforced by `architectureCheck`)

| Module | Allowed project dependencies | Actual |
|---|---|---|
| core | none | none |
| rendering | core | core |
| research | core, rendering | core, rendering |
| lwjgl3 | core, rendering | core, rendering |
| android | core, rendering | core, rendering |

Direct and resolved production compile/runtime configurations (including Android variants) are
checked, so transitive project leakage is rejected. The graph is acyclic.

## Logical package graph

| From | To | Class references |
|---|---|---:|
| `com.dungeonMaster.geography` | `com.dungeonMaster.generation` | 69 |
| `com.dungeonMaster.geography` | `com.dungeonMaster.geography.regionalstage` | 74 |
| `com.dungeonMaster.geography.regionalstage` | `com.dungeonMaster.generation` | 4 |
| `com.dungeonMaster.geography.regionalstage` | `com.dungeonMaster.geography` | 317 |
| `com.dungeonMaster.runtime.streaming` | `com.dungeonMaster.spatial` | 65 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.generation` | 9 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.geography` | 17 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.spatial` | 3 |
| `com.dungeonMaster.spatial` | `com.dungeonMaster.geography` | 57 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.generation` | 1 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.geography` | 2 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.spatial` | 22 |
| `com.dungeonMaster.terrainresearch` | `com.dungeonMaster.generation` | 1 |

8 packages, 13 package edges, 1 non-trivial strongly connected component.

## Detected cycle

```text
com.dungeonMaster.geography -> com.dungeonMaster.geography.regionalstage
com.dungeonMaster.geography.regionalstage -> com.dungeonMaster.geography
```

The SCC contains two packages joined by 391 class reference pairs (74 one way, 317 the other).
It is structural, not an incidental pair of collaborating classes. Example edges:

- `geography.AdaptiveRegionalRefinement -> regionalstage.ConflictAwareRegionalRouter`
- `geography.RegionalDestinationMismatchInput -> regionalstage.RegionalRoutingResult`
- `geography.RegionalPhysicalPortPublication -> regionalstage.RegionalPreparedBoundary`
- `regionalstage.AdaptiveCandidateRoute -> geography.AdaptiveFlowPath`
- `regionalstage.AdaptiveTransitContext -> geography.SpatialBoundaryPort`
- `regionalstage.ProductionRegionalLakeFeedbackDrainageResolver -> geography.RegionalDrainageResolver`

No allowlist was applied. This is a real existing violation of the logical package direction and
is recorded as such; ARCH-001 remains PARTIAL until a real boundary correction (for example
publishing shared regional contracts from a lower package) removes the cycle and a permanent
cycle analyzer with fixtures enforces it. It was not resolved in this phase because it spans
391 references across two packages and requires a dedicated, numerically characterized
refactoring checkpoint.

## Direction summary (condensation, acyclic part)

`terrainresearch -> generation <- geography/regionalstage <- spatial <- streaming`,
`terrain -> spatial/geography/generation`, `runtime/terrain -> geography/spatial/generation`.

`geography -> generation` is one-way and matches the established prohibition on global hydrology
depending on geography. No global-hydrology (`generation`) class references geography.
