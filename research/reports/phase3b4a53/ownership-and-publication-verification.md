# Ownership and publication verification - Phase 3B.4a.5.3

Rules applied at every extraction: borrowed vs caller-owned vs transferred vs single-use
workspace vs immutable configuration vs published snapshot are distinguished in KDoc on each
new workspace; a Kotlin read-only type or `val` is never treated as deep immutability;
no blanket defensive copying was added or removed.

Verified ownership decisions in the new code:

- Global generation stages (`LegacyHydrologyStages`): `PriorityFloodFill.Result` owns
  filled/parent arrays for the resolve call; `LandRunoffAccumulator` owns landCells across its
  two phases by explicit lifecycle contract; `LegacyLakeCascadeBuilder` creates and returns
  `lakeIds` (the former out-parameter mutation is now publication inside its Result);
  `LegacyRiverNetworkTracer` owns riverMask/paths. The only static state remains the
  documented `HydrologyResolver.neighbors` lookup (new element type `HydrologyNeighbor`,
  allowlist descriptor updated in the same commit).
- `RasterTerminalMemo` / `GlobalHydrologyGraphConstructor`: memo and nodes/edges/issues are
  per-build; the published graph keeps the former linked-map insertion order; segments are
  built after validation exactly as before.
- Routing workspaces: `PathSearch`/`PathSearchWorkspace`/`MovementSearch`/
  `ShorelineRasterization`/`LakeCoverageAccumulator`/`DeepInteriorSelection`/
  `ConnectedFloodSearch` are single-use, publish only scalars/fresh arrays, and are discarded.
- Regional routing workspace: unchanged ownership - adopted by reference, mutated by
  embedders, transferred exactly once at `publish` in the drainage-feedback stage; downstream
  stages treat the published result as read-only (existing contract tests pass).
- Snapshot publication: `RegionalSnapshotAssembler.assembleFrom` reuses the former inline
  expressions (`toMap()`, `copyOf()`, set copies) at the same points; nothing previously
  shared became copied or vice versa.
- `RegionalTerrainResultDetacher`: preserves the exact former `copyResult` semantics field by
  field - arrays `copyOf`, drainage nested copy, plain (mutable) `toList()`/`toMap()` results,
  shared port objects inside the spatial contract copy, shared identity/ledger fields.
  Snapshot *accessors* (unmodifiable views, per-port copies, elevation copy counter) are
  untouched and remain the separate, stricter surface.
- Grouped inputs (`RegionalDrainageResolutionInput`, `PathSearchGrid`, `DeepInteriorGrid`,
  `RefinedPatchGrid`, `RegionalTerrainGenerationRequest`, ...): constructed once per call by
  reference to caller arrays; no copies introduced at grouping boundaries.

Retained-object evidence: GH25/RP24/RD22-style tests, request-order verification, snapshot
mutation-isolation tests and the partition-contract retained-instance tests all pass at the
final revision (see `complete-test-suite-inventory.md`). Published-object fingerprinting in
the differential corpora is unchanged (exact hashes), which also proves no workspace alias
leaks into fingerprinted outputs.
