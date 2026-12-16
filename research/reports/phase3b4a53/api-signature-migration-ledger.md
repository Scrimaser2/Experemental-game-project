# API signature migration ledger - Phase 3B.4a.5.3

All LongParameterList migrations were inventoried against actual visibility, callers (main,
research, test, researchTest, headlessTest, rendering, lwjgl3, android, research module) and
data-class/constructor semantics before editing. No consumer exists outside the repository for
any migrated signature (verified by grep across all source sets at `b16fdeb`); every migration
is source-level breaking by design and was applied atomically across all in-repo consumers.
Binary compatibility is not claimed for any migrated signature (Section 9 of the task prompt).

| # | Old signature (params) | Visibility / consumers | New grouped contract | Defaults / semantics preserved |
|---|---|---|---|---|
| 1 | `RegionalDrainageResolver.resolve(12)` | public object; main regionalstage x3 positional, research replay x1 named, ~40 test sites; zero rendering/android/lwjgl3/research-module callers | `resolve(input: RegionalDrainageResolutionInput)` promoting the pre-existing internal `RegionalDrainageTerrainInput` / `RegionalDrainageFlowSources` / `RegionalDrainageConstraints` to public with the old defaults moved into them (`importedFlow=emptyMap`, `mandatoryDownstream=emptyMap`, `riverThreshold=0.0`, `tolerance=1.0`, `maxConditioning=100.0`, anchors `=null`) | identical defaults, validation order/messages, buffer aliasing (no new copies when grouping); `RegionalDrainageResult` untouched. 42 call sites migrated mechanically (arg-parser transform) + compiled. |
| 2 | `ConflictAwareRegionalRouter.findPath(10)` | internal object; main x3 files + tests | `findPath(start, end, grid: PathSearchGrid, constraints: PathSearchConstraints = PathSearchConstraints())`; budget default becomes nullable `maxExpandedNodes ?: width*height*4` resolved inside (identical value and require) | endpoint eligibility, budget-exhausted semantics, existing-downstream/conflict rules unchanged. |
| 3 | `ConflictAwareRegionalRouter.findRoutes(7)` (not flagged, migrated for coherence with #2) | internal; main x1 + test x1 | `findRoutes(requests, surface: RouteSetSurface, policy: RouteSetPolicy = RouteSetPolicy())` | distinct-id/maxReroutes requires, reroute counting and restore dance unchanged. |
| 4 | `AdaptiveRegionalRefinement.refine(12)` | public object; main x1 (`RegionalAdaptiveTransitResolver`, inside `runCatching`), tests x5 | `refine(grid: RefinedPatchGrid, budget: RefinedPatchBudget, sources, connectors = emptyList())` | source validation messages/tolerances (1e-7/1e-6), node/sum order, connector bound (incl. the historical missing-origin quirk), exception behaviour relied on by `runCatching`. |
| 5 | `AdaptiveRegionalRefinement.routeTypedConnector(16)` | public object; main x3 + tests x3 | `routeTypedConnector(crossing: TypedConnectorCrossing, target: TypedConnectorTarget, grid: TypedConnectorFineGrid, conditioning: TypedConnectorConditioning = TypedConnectorConditioning())` | require guards, both conditioning branches (incl. ulp-inversion clamp), deviation checks and null returns unchanged. |
| 6 | `RegionalLakeWetSubcellSelector.selectDeepInterior(9)` | public object; main x1 + core tests x2 | `selectDeepInterior(grid: DeepInteriorGrid, floodedCoverageByL1Cell, conditioning: DeepInteriorConditioning = DeepInteriorConditioning())` | paired-null validation site preserved; comparator chain (distance, validity score, correction preference, terrain, cell) byte-identical arithmetic. |
| 7 | `RegionalLakeBoundaryValidator.validate(9)` | public object; research replay x1 + tests x5 | `validate(first: BoundarySide, second: BoundarySide, grid: SharedEdgeGrid)` | issue order/strings, vertical-wins orientation priority, merge epsilon 1e-6, terrain-mask diagnostics (including the missing-measurement issue when no edge is shared). |
| 8 | `RegionHydrologyContract` plain-class ctor (10) | public class, constructed only at `HierarchyPhase3A.contract`; properties read in research/tests | `RegionHydrologyContract(identity: HydrologyContractIdentity, bounds, parentSize, contents: RegionContractContents)`; `version/generatorVersion/seed` become delegated vals with identical values; five unmodifiable body properties copied verbatim from `contents.*` | plain-class identity equals/hashCode unchanged (no data-class conversion); defensive-copy semantics pinned by existing freeze tests. |
| 9 | `GlobalHydrologySnapshot` plain-class ctor (13) | public class, constructed only at `HierarchyPhase3A.snapshot` | `GlobalHydrologySnapshot(identity, size, worldExtentM, cellSizeM, arrays: SnapshotArrays)` with delegated identity vals | same defensive copies; identity semantics unchanged. |
| 10 | `Phase2FSpatial.traverse(10)` | internal object; research x4 sites + tests x2 | `traverse(grid: MovementGrid, endpoints: MovementEndpoints, profile)` | cost-only PQ ties, dx/dy k-order, crossings-inside-improvement-branch, slope formula unchanged. |
| 11 | `RegionalTerrainGenerator.generate(14)` | internal object; runtime provider x1 (8 positional + 2 named), research runners x6, tests/headless x12; entrypoint name and package unchanged | `generate(request: RegionalTerrainGenerationRequest)` (internal, in `geography` package as established in 5.1) | all defaults identical (`config`, shared boundary map, lake imports/cascades, precomputed contracts/identity, metrics optional); precomputed reuse vs uncached modes, `graphIdentity` lazy resolution and request-order behaviour verified by differential + request-order tests. |

Explicitly not migrated:

- `RegionalDrainageResolver.boundedBreachConditioning` (3 params, internal) - unchanged.
- Data-class constructors with >8 fields (e.g. `RegionalLakeContract` 23, `RegionalTerrainResult` 48) -
  empirically not flagged by LongParameterList (Detekt ignores data classes here) and untouched,
  preserving equals/hashCode/copy/destructuring and serialization shapes.
- `RegionalTerrainGenerator.constrainedPath` / `graphIdentity` (<=8 params) - signatures unchanged.
- No overload with >8 parameters was retained, no varargs/suppression/baseline trick was used,
  and no `typealias` is presented as binary compatibility. There is therefore **no compatibility
  blocker**: every flagged signature had only in-repository consumers, so criterion A14 is met
  within the declared scope. A hypothetical external consumer of the pre-5.3 public surfaces
  (`RegionalDrainageResolver.resolve`, `AdaptiveRegionalRefinement.refine/routeTypedConnector`,
  `RegionalLakeWetSubcellSelector.selectDeepInterior`, `RegionalLakeBoundaryValidator.validate`,
  the two plain-class constructors) would require a source migration; none exists in-tree.

Equality/default/invalid-input characterization: the pre-existing suites for every migrated
contract were run at each checkpoint (drainage RD-style/resolver tests, `AdaptiveRegionalRefinementTest`,
`RegionalLakeContractTest` selection/validation cases, `HierarchyPhase3ATest` freeze + hash tests,
`Phase2FSpatialTest`, regional differential in both cache modes for the generator request).
