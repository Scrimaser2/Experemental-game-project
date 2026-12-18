# Refactoring checkpoint ledger

All checkpoints are research-only and behavior-preserving. "Equivalent" means a complete
artifact-tree comparison with the Replay policy (only source-defined telemetry columns
declared volatile: `phase-performance.elapsed_ms/heap_used_bytes`,
`generation-dependency-metrics.dependency_closure_ms`,
`qualification-checkpoints.source_revision`). No numerical tolerance was added.

| CP | Scope | Transferred code | Scientific invariants | Verification | Findings before -> after | First divergence / fix |
|---|---|---|---|---|---|---|
| CP1 | Independent helpers: CSV sink and quoting, graph reachability and cascade identity, shoreline stitcher, whole/component/contract digests, stitched map and L1 raster/CSV | `CsvRowStream`, `csv`, `graphHasPath`, `graphHasPathAcrossRegions`, `canonicalLakeCascadeIdentity`, `stitchLakeShoreline`, `hashResult`, `hashResultComponents`, `hashContract`, `writeStitchedMap`, `writeL1LayerArtifacts`, `grayscale` | Digest record order, raw IEEE bits, sorted traversal, raster draw order | `:core:compileResearchKotlin` EXIT 0; single-case replay `24301:27905:28079` compared to the pre-change reference | 20 -> 20 (all still reported on the unchanged `main`/class) | None in artifacts; compile errors fixed for real inferred types (`EffectiveFlowEdge`, `RegionalPartitionResult`, `List<String?>`, `RegionalLakeShorelineGeometry`) |
| CP2 | Lake measurement and balance, artifact sinks, generation stage, lake graph scope, per-transfer orchestration | `LakeScope`, `LakeMeasurement`, `lakeScope`, `independentlyMeasureLake`, all artifact collectors, `generateInOrder`/constraint derivation/fingerprint passes, support-region discovery, transfer pipeline | Cache identity, recursion cycle guard, generation order, constraint reproducibility, support-region order | Compile EXIT 0; single-case replay equivalent | 20 -> 20 (main still monolithic until CP2's final wiring) | Compile-only fixes (nested type shadowing, `cachedMeasurement`/`cachedMeasurements` accessors) |
| CP3 | Finding closure: hash/component/contract owners split; geometry, contract, spillway, boundary, cross-elevation, region exports split; entrypoint reduced to 48 lines | `ReplayHashes`/`ReplayComponentHashes`/`ReplayNetworkComponentHashes`/`ReplayContractHash`; `ReplayLakeSubcellExports`; `ReplayLakeSpillwayExports`; `ReplayRegionExports`; `ReplayMapArtifacts` | Same as above plus shoreline row field order and spillway status precedence | Compile EXIT 0; `:core:detektResearch` EXIT 0; seven-scope Detekt: only inherited rendering 7; single-case replay equivalent | 20 -> 0 (research); unique debt 27 -> 7 | First full-corpus comparison found 3 deterministic spillway differences (lake 61, case `24301:26505:26679`): the lazy per-lake measurement must run before the spillway export. Fixed by calling `measurement(lakeId)` in `ReplayLakeSpillwayExports` (original line-661 semantics); single-case `24301:26505:26679` and gzip differentials then EQUIVALENT; full corpus and clean gates rerun on the fixed tree |

## Static finding closure

Every CR-050..CR-069 identity is closed by source change only. No suppression, baseline,
exclusion, threshold or rename trick was used; `docs/architecture/detekt.yml` and all
`detekt-baseline.xml` files are unchanged.

## Full-corpus verification

See `replay-differential-characterization.md` for the 14-case combined differential receipt.
