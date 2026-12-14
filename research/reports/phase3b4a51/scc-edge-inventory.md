# SCC edge inventory (`geography` ↔ `geography.regionalstage`, before state)

Source: baseline `jdeps` over 617 compiled Core main classes at `a0a2b89`
(`raw/baseline/jdeps-core-main.txt`); 391 distinct class-reference pairs cross the
two packages (74 + 317). Grouping below is by top-level class; the full
pair-level inventory is `raw/baseline/analyzer/class-edges.csv` (2,380 internal
class edges across all packages).

## `geography -> regionalstage`: 74 pairs, 6 source classes

| Source (geography) | Pairs | Targets (regionalstage) | Responsibility |
|---|---:|---|---|
| `RegionalTerrainGenerator` (object) | 66 | 58 stage/input/result classes (top: `RegionalRoutingResult` 6 counting inner classes) | Orchestration: calls routing, lake, drainage-repair, shoreline, evidence and snapshot stages |
| `AdaptiveRegionalRefinement` (object) | 2 | `ConflictAwareRegionalRouter` | Kernel calling the conflict-aware path search stage |
| `RegionalSharedBoundaryConditioning` | 2 | `RegionalRoutingResult` | Publication conditioning consuming routing result |
| `RegionalPhysicalPortPublication` | 2 | `RegionalPreparedBoundary`, `RegionalRoutingResult` | Port publication from repaired routing state |
| `RegionalDestinationMismatchInput` | 1 | `RegionalRoutingResult` | Diagnostic input record referencing the result type |
| `RegionalDestinationMismatchWorkspace` | 1 | `RegionalRoutingResult` | Diagnostic traversal over the routing result |

Every representative edge named in the task was verified against source and
bytecode: `AdaptiveRegionalRefinement -> ConflictAwareRegionalRouter`,
`RegionalDestinationMismatchInput -> RegionalRoutingResult`,
`RegionalPhysicalPortPublication -> RegionalPreparedBoundary` all exist as
imported/called references, not generated artifacts.

## `regionalstage -> geography`: 317 pairs, ~50 target top-level classes

Dominant targets (pairs): `RegionId` 25, `RegionalDrainageResult` 23,
`OwnedRegionBounds` 19, `RegionOwnership` 18, `SpatialBoundaryPort` 18,
`PhysicalBoundaryTransfer` 15, `PhysicalCellInventory` 13,
`RegionalLakeCascadeTransfer` 13, `RegionalTransitSegment` 11,
`TypedAdaptiveConnectorRoute` 11, `RegionalPhysicalBoundaryPort` 9,
`RegionalPartitionResult` 9, `AdaptiveFlowPath` 7,
`EffectiveHydrologyGraphV1` 7, `RefinedCellId` 7, `AdaptiveRefinementPatch` 7,
`RegionalLakeFootprintFragment` 7, `RegionalRouteDestination` 7,
`PhysicalWaterTermSplitter` 7, `SplitPhysicalWaterTerms` 7,
`RegionalLakeGraph` 6, `RegionalTerrainConfig` 6, plus behavioral targets such as
`RegionalDrainageResolver` (interface, 2), `AdaptiveRegionalRefinement` (4),
`SpatialTransferProjector` (3), `RegionalLakeTerrainFloodMeasurer` (2),
`RegionalLakeShorelineRasterizer` (2), `ParentRouteLakeDestinationResolver` (1).

Classification: almost all backward edges are **value contracts and kernels**
(stage inputs/results, geometry, partition/drainage records) — i.e. the stages
correctly depend downward on geography-owned contracts. The cycle existed because
the orchestrator (`RegionalTerrainGenerator`, geography) sat *above* the stages
while sharing their package layer. The correction therefore moves the
orchestration/stage-side callers into `regionalstage` and leaves every contract
in `geography` (see `boundary-correction-map.md`); no contract required an
interface inversion, and no edge was hidden by renaming or rescoping.

## Generated references

Kotlin file facades (`*Kt`), inner/lambda classes (`$`) and `when` mapping classes
are ordinary compiled classes in the inventory (617 includes them). The
orchestrator's own generated inner classes reference the enclosing
`RegionalTerrainGenerator`; the logical policy classifies them as
`regional.orchestration` by prefix override, and the legacy spatial gate exempts
exactly those self-references (stage→orchestrator references remain forbidden in
both gates and fixture-proven).
