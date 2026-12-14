# Boundary correction map

Direction established: `regionalstage (orchestration + stages) -> geography
(contracts, kernels, global hydrology) -> generation`. Lower contracts never
depend upward; stages never depend on the orchestrator.

## Moves (package-only; bodies byte-identical to `a0a2b89`)

| Moved from `geography` | Moved to `regionalstage` | Stays behind in `geography` (same file) |
|---|---|---|
| `RegionalTerrainGenerator` object | `regionalstage/RegionalTerrainGenerator.kt` | `RegionalTerrainConfig`, `RegionalTerrainResult`, `RegionalLakeSpillwayImport`, `RegionalLakeCascadeTransfer`, `RegionalPhysicalBoundaryPort`, `RegionalResolvedWaterLedger` |
| `AdaptiveRegionalRefinement` object | `regionalstage/AdaptiveRegionalRefinement.kt` | `RefinedCellId`, `RefinedPhysicalSource`, `RefinedNode`, `AdaptiveFlowPath`, `AdaptiveRefinementPatch`, `TypedAdaptiveConnectorRoute`, `AdaptiveRegionalLedger`, `SharedBoundaryElevation(+Resolver)`, `RefinedSourceContribution`, `TypedPhysicalConnector` |
| `RegionalPhysicalPortPublication` | `regionalstage/RegionalPhysicalPortPublication.kt` | — |
| `RegionalSharedBoundaryConditioning` | `regionalstage/RegionalSharedBoundaryConditioning.kt` | — |
| `RegionalDestinationMismatchDiagnostics` (+`Input`, `Workspace`) | `regionalstage/RegionalDestinationMismatchDiagnostics.kt` | — |

Verification: a script compared each moved body and each retained contract segment
against `git show a0a2b89:<path>` — byte-identical (only package/import headers
differ). `RegionalRoutingWorkspace` was **not** moved into any shared package; it
remains a single-use mutable workspace in `regionalstage`, and the published
`RegionalRoutingResult`/`RegionalSnapshotAssembler` → workspace prohibition is
preserved in both the legacy spatial gate and the new analyzer class rule.

## FQCN changes and consumer updates

Changed FQCNs (old `com.dungeonMaster.geography.X` → new
`com.dungeonMaster.geography.regionalstage.X`): `RegionalTerrainGenerator`,
`AdaptiveRegionalRefinement`, `RegionalPhysicalPortPublication`,
`RegionalSharedBoundaryConditioning`, `RegionalDestinationMismatchDiagnostics`,
`RegionalDestinationMismatchInput`.

Consumers updated in the same commit: `RuntimeRegionalTerrainProvider`,
`HeadlessRuntimeQualification`, research runners
(`TerrainHierarchyPhase3A2`, `...2bReplay`, `...Phase3A4aOriginalStageCReplay`,
`Phase3A4bRuntimeBenchmark` including its class-file SHA path string), and tests
(`RegionalTerrainGeneratorTest`, `AdaptiveRegionalRefinementTest`,
`GlobalHydrologyRetainedContractTest`, `RegionalPartitionContractTest`,
`RegionalLakeContractTest`, `RegionalLakeDifferentialCharacterizationTest`);
stale `geography.AdaptiveRegionalRefinement` import removed from
`RegionalDrainageRepairCoordinator`. Android, rendering and lwjgl3 compile
unchanged (no references to the moved FQCNs).

Compatibility limits (explicit): Kotlin `typealias` was **not** used (it would not
preserve Java binary compatibility and would keep a misleading second name). Any
out-of-repository Java/Kotlin consumer compiled against
`com.dungeonMaster.geography.RegionalTerrainGenerator` must recompile against the
new package; there are no reflection, serialization or string-FQCN consumers in
this repository (searched). Established signatures are unchanged:
`RegionalTerrainGenerator.generate(...)`, `graphIdentity` behavior,
`ConservativeHydrologyResolver.resolveTerrain`,
`EffectiveHydrologyGraphBuilder/Validator`, `RegionalPartitionResult.contract`,
`RegionalDrainageResolver.resolve` — all verified by the unchanged differential
corpora (18/18, 163/163, pinned identities) and the 432-test suite.

## Risk assessment per slice

Package-only relocation with byte-identical bodies: no arithmetic, traversal,
random-consumption, hashing (canonical identities contain no package names) or
allocation changes. The only behavioral surface is FQCN/import resolution, covered
by compilation of every source set (`main`, `test`, `research`, `researchTest`,
`headlessTest`, rendering, lwjgl3, android) and the full differential suites.
