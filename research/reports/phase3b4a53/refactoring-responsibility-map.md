# Refactoring responsibility map - Phase 3B.4a.5.3

Ownership rule applied throughout: each extracted unit has one cohesive responsibility, explicit
constructor/method inputs, receives state explicitly (no captured mutable generation state), and
publishes only owned results. No universal GenerationContext/HydrologyContext was introduced.

## Checkpoint B (global generation)

- `BiomeResolver` (object): public entrypoints only. Private `applyShoreline`,
  `hasCardinalNeighbor`, `applyAquaticProximity` + nested `AquaticProximitySearch` workspace
  (distance field/queue owned per call; publishes cell mutations only).
- `ConservativeLakeSolver`: `buildSweepEvents` (event construction + initial balance),
  `LakeBalanceSweep` (level integration workspace; slopes applied after recording each level),
  `collectKnotRoots`, `selectSolution` (stable root selection and verbatim failure messages).
- `TerrainNoiseSampler` (private, NoiseFields.kt): owns warp/simplex streams per generation;
  `createContinents` is the sole Random consumer (original draw order verbatim).
- `LegacyHydrologyStages.kt`: `PriorityFloodFill` (filled/parent ownership), `D8FlowDirectionDerivation`,
  `LandRunoffAccumulator` (two-phase: budget+accumulation, then watershed labeling - the timing
  checkpoints in `HydrologyResolver.resolve` sit exactly between the phases),
  `DepressionLabeler`, `DepressionBasinBuilder`, `LegacyLakeCascadeBuilder` (single-use workspace
  owning lakes/transfers/adjustments/lakeIds; `passThrough` forwarding order preserved),
  `LegacyRiverNetworkTracer` (source selection + path stepping; lake restart semantics).

## Checkpoint C

- `RasterTerminalMemo`: downstream-walk memoization with path compression (one instance per build).
- `GlobalHydrologyGraphConstructor`: cell-node, D8-edge, sink-edge, lake-node, reference/cycle
  validation stages over its own nodes/edges/issues accumulators; publish order (cell nodes,
  then lake nodes in the same linked map) unchanged.
- `ConservativeRegionPartitioner`: duplicate-issue and per-transfer issue collectors (pure, ordered).
- `IndependentLakeWaterBalanceReconstructor`: `validateEvidence`, `reconstructOutflow`,
  `collectDiscrepancies` - the four early-return channels stay inline in `reconstruct` because
  each encodes a distinct null-field contract.

## Checkpoint D

- `ConstrainedRegionalRouter`: `applyConditioningPath` outcome type (mutation-before-check order
  preserved) and `PathSearch` workspace (cost-only queue ties untouched).
- `ConflictAwareRegionalRouter`: `PathSearchWorkspace` (one search) and `RouteSetBuilder`
  (ordered requests, composed-map reconstruction, bounded repair with restore semantics).
- `AdaptiveRegionalRefinement`: `validateSourceBudget` / `refinedNodes` /
  `requireConnectorsWithinPatch`, `TypedConnectorRouter` (endpoint guards, unshared/shared
  conditioning branches), `hasAcyclicRouteOrder` (Kahn) and `applyConditioningPasses`.
- `RegionalDrainageResolver` is a one-line facade over the pre-existing staged solver
  (`RegionalDrainageResolution` + topology/conditioning/accumulation stages, unchanged).

## Checkpoint E

- `RegionalLakeFootprintRefiner`: `intersectingParentsByLake` (filter+group),
  `LakeCoverageAccumulator` (clipped squares, coverage, authoritative area, summary).
- `RegionalLakeGraphValidator`: five ordered issue-producing stages.
- `RegionalLakeShoreline`: `ConnectedFloodSearch` (measured flood BFS workspace),
  `DeepInteriorSelection` (support/distance/allocation with the original comparator keys),
  `RegionalLakeBoundaryValidator` stages (grid issues, orientation, wet counts, geometric
  lengths, terrain-threshold counts), `ShorelineRasterization` (clipped rects, edge-union
  segments with exact-bit grouping, touching components).

## Checkpoint F

- `HierarchyContractExtractor` (single-use): terminal memo, segment index, boundary ports
  (X-edges before Y-edges), boundary elevations (west/east/south/north), catchment constraints.
- `HierarchyPhase3A.refine` helpers: `sampleRefinedGrid`, `regionalRunoff` (half-open test kept),
  `canonicalRefinementText` (append order = identity contract), `refinementMessage`.
- `Phase2FSpatial`: `floodLandComponent`, `selectUnfinished`/`relaxFrom`, `MovementSearch`
  workspace (cost-only ties, crossings recorded inside the improvement branch).
- `RegionalRiverMetricsResolver`: `buildRiverGraph`, `riverEdgeLengthM`, `collectNewTributaries`.
- `ReconstructedGameplayTerrainSurface.gridSample`: per-cell decision with status precedence.

## Checkpoint G

- `RegionalTerrainGenerator.generate(request)`: sequencing only (6 stage calls + 3 early returns).
- `RegionalRegionPreparation`: elevation field -> boundary -> child ownership -> source allocation
  -> lake geometry; owns the two metric records at their original points.
- `RegionalLakeDestinationAssembly`: lake terminals -> boundary/spillway flows -> parent terminals
  -> destination resolution; returns the two established early unsupported results verbatim.
- `RegionalRoutingEmbeddingStage`: workspace/input construction -> transit/parent embedding ->
  metric record -> conflict classification (budget > transit-prefix > unsatisfied).
- `RegionalDrainageFeedbackStage`: fixed downstream -> alignment (workspace-alias mutation before
  publication) -> base drainage (+metric) -> spillway feedback -> bounded repair -> publish ->
  shared-boundary conditioning.
- `RegionalFlowEvidenceStage`: shoreline construction -> flow measurement -> water balance ->
  destination diagnostics -> water accounting (+metric) -> connector qualification -> inflow
  attribution -> bathymetry reconciliation.
- `RegionalQualificationAssembly`: lake graph -> shoreline qualification -> qualification ->
  PASS-gated failure message -> validation metric -> physical port publication.
- `RegionalSnapshotAssembler.assembleFrom`: builds the four existing snapshot groups with the
  former inline copy/transfer expressions verbatim; `RegionalTerrainResultDetacher`: snapshot
  detached-copy groups (drainage, ports, spatial contract, patches, footprints, shorelines).

All new stage classes are in `geography.regionalstage` (internal), discovered automatically by
the package/logical/internal gates; none depends on `RegionalTerrainGenerator`.
