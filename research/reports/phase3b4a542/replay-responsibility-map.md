# Replay responsibility map

Source: `core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt`
at phase start (`c948725a517ba3476d31c5811de8da7b3aa8bfa8`), 2,309 physical lines.

Every meaningful block of `main` and every helper is listed with its original span, purpose,
ownership and related ledger IDs. "Span" is 1-based inclusive in the phase-start file.

## Top-level declarations

| Span | Declaration | Purpose | Mutable state | Side effects | Consumers | Proposed owner | CR IDs |
|---|---|---|---|---|---|---|---|
| 23-30 | `canonicalLakeCascadeIdentity` | Decides whether a graph edge is a canonical lake-cascade transfer identity. | none | none | Replay, `RegionalLakeContractTest` | `ReplayGraphPaths` (top-level, same package/visibility) | - |
| 32-2309 | `object TerrainHierarchyPhase3A2bReplay` | Research entrypoint and replay orchestration. | see below | CSV/PNG artifacts | Gradle `:core:terrainHierarchyPhase3A2bReplay`, tests, StageC replay, benchmark support | thin entrypoint + collaborators | CR-066 |

## Private helpers inside the object

| Span | Declaration | Purpose | Inputs | Outputs | Mutable fields | Side effects | Lifetime | Order dependency | Numerical/hash contract | Proposed owner | CR IDs |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 34-52 | `CsvRowStream` | Streaming CSV sink with optional gzip and periodic flush. | file, header | AutoCloseable | writer, rowsWritten | writes file | transfer/run | rows appended in call order | none | `ReplayCsvSink` | - |
| 54-68 | `graphHasPath` | BFS over one regional lake graph. | graph, start, target | Boolean | local | none | call | edge iteration order only affects speed | none | `ReplayGraphPaths` | - |
| 70-93 | `graphHasPathAcrossRegions` | BFS over cross-region qualified lake graph. | results, start, target | Boolean | local | none | call | same | none | `ReplayGraphPaths` | - |
| 95-104 | `cases` | Source-defined transfer corpus. | none | List<Pair<Long,String>> | none | none | process | order defines run order | none | `ReplayOptions`/`ReplayCases` | - |
| 106-1609 | `main` | Full replay: CLI, world/graph/partition, per-transfer support scope, generation, lake measurement, exports, rendering. | args | Unit | ~40 collectors and per-transfer maps | writes artifacts | process | strict stage order | hash/measurement order | decomposed below | CR-050, CR-056, CR-060, CR-067 |
| 1612-1632 | `localSourceRunoffRoutedToLake` | Sums local runoff whose drainage terminal is the lake. | result, lakeId | Double | local | none | call | downstream traversal order | sum order over source indices | `ReplayLakeFlowMeasurement` | - |
| 1635-1654 | `incomingPortFlowsRoutedToLake` | Actual/expected port flow sums routed to lake. | result, lakeId | Pair<Double,Double> | local | none | call | port order | sum order | `ReplayLakeFlowMeasurement` | - |
| 1656 | `csv` | Quotes one CSV token. | String | String | none | none | call | none | exact escaping | `ReplayCsvSink` companion | - |
| 1658-1664 | `StitchedLakeShoreline` | Stitched mask result carrier. | - | - | - | - | - | - | - | `ReplayShorelineStitcher` | - |
| 1667-1718 | `stitchLakeShoreline` | Unions fine wet masks, extracts segments/components/odd vertices. | results, lakeId, terrainThreshold | StitchedLakeShoreline? | local | none | call | sorted traversal; linked set order | exact geometry | `ReplayShorelineStitcher` | CR-051, CR-057 |
| 1720-1831 | `hashResult` | Whole-state SHA-256 over ordered digest records. | result | hex String | digest | none | call | record order is the contract | full hash contract | `ReplayHashes` | CR-052, CR-059 |
| 1834-1995 | `hashResultComponents` | Seven named component SHA-256 hashes. | result, seed, hydrologyConfig, config | Map | digest | none | call | component and record order | component contract | `ReplayHashes` | CR-053, CR-064 |
| 1997-2000 | `RegionalStateFingerprint` | Composite fingerprint carrier. | - | - | - | - | - | - | - | entrypoint (public contract) | - |
| 2002-2016 | `regionalStateFingerprint` | Composite v2 fingerprint from whole hash + components. | result, seed, configs, existing hash | RegionalStateFingerprint | digest | none | call | component sorted order | composite contract | `ReplayHashes` | - |
| 2018-2068 | `hashContract` | Regional hydrology contract digest. | contract, spatialHash | hex String | payload | none | call | append order is the contract | contract digest | `ReplayHashes` | CR-054, CR-065 |
| 2070-2121 | `writeStitchedMap` | Diagnostic stitched PNG with mandatory routes and crossings. | file, transfer, contracts, results, cellSize | Unit | local | PNG + L1 artifacts | transfer | draw order | none | `ReplayMapArtifacts` | - |
| 2124-2303 | `writeL1LayerArtifacts` | Ten diagnostic PNG layers, parent lake raster and per-cell CSV. | file, results, region ranges, tile size | Unit | local | PNG/CSV | transfer | layer write order | exact raster geometry | `ReplayMapArtifacts` | CR-055, CR-058, CR-062, CR-068 |
| 2305-2308 | `grayscale` | Maps [0,1] to gray ARGB. | Double | Int | none | none | call | none | exact rounding | `ReplayMapArtifacts` | - |

## `main` block decomposition

| Span | Purpose | Input/output | Mutable state | Consumers | Lifetime | Order dependency | Proposed owner |
|---|---|---|---|---|---|---|---|
| 106-116 | CLI: output directory, gzip flag, case filter, mkdir. | args -> out/selectedCases | none | everything | process | filter preserves corpus order | `ReplayOptions` |
| 117-168 | Artifact row headers and collectors (38 in-memory, 9 streamed). | - | all collectors | every stage | process | header text is artifact schema | `ReplayTransferArtifacts`, `ReplayLakeLedgerArtifacts`, `ReplayStreamingArtifacts` |
| 170-184 | Source revision and dirty-worktree fingerprint. | git -> checkpoint fields | digest | checkpoint rows | process | computed before cases | `ReplayProvenance` |
| 185-188 | Per-seed world/hydrology/config. | seed -> world, hydrologyConfig | none | seed stage | per seed | before graph | `ReplaySeedRun` |
| 189-201 | Resolved hydrology, effective graph, audits, inventory, partition, phase row. | world -> graph, partition | phasePerformanceRows | transfer stage | per seed | strict | `ReplaySeedRun` |
| 203-210 | Missing-transfer handling. | transferId | rows, failureRows | per transfer | transfer | first check | `ReplayTransferRun.prepare` |
| 211-213 | Projection and initial region set. | transfer -> projected, hash, originalRegions | none | transfer | transfer | before lake scope | `ReplayTransferRun.prepare` |
| 214-221 | Lake ids touching the transfer. | graph/partition/inventory | `lakeIdsTouchingTransfer` | scope | transfer | sorted set | `ReplayLakeGraphScope.selectLakeIds` |
| 222-238 | Parent spacing, physical lake inventory, fragment regions. | inventory -> map/functions | lakeFragmentRegionsById | scope | transfer | strict | `ReplayLakeGraphScope.fragmentRegions` |
| 239-261 | Outlet-region discovery through upstream lake nodes. | graph -> outletRegions, visitedLakeIds | pending/visited sets | scope | transfer | `minOrNull` order | `ReplayLakeGraphScope.collectOutlets` |
| 262-280 | Downstream spillway closure and fragment owner registration. | graph | spillwayPathLakeIds, lakeNeighborhoodRegions | measurement | transfer | `minOrNull` order | `ReplayLakeGraphScope.collectSpillwayPath` |
| 281-328 | Authoritative spillway outflow reconstruction, import/cascade split, region imports, downstream fragments. | graph | reconstructedLakeOutflows, imports/cascades, spillwayImportsByRegion | generation | transfer | sorted lake order | `ReplayLakeGraphScope.reconstructOutflows` |
| 329-347 | Lake path/catchment/incoming-path regions. | graph/partition | lakePathRegions, lakeCatchment*, lakeIncomingPathRegions | support | transfer | sequence order | `ReplayLakeGraphScope.supportRegions` |
| 348-369 | Independent lake required regions, union support, three deterministic orders. | graph/partition | independentLakeRequiredRegions, supportRegions, normal/reverse/randomized | generation | transfer | sorted order; reverse/randomized formulas | `ReplayLakeGraphScope` |
| 370-386 | Regional config and `generateInOrder` with performance bookkeeping. | order, constraints | generatedRegionInstances, generationCountByRegion, phase rows | generation | transfer | exact generation order | `ReplayTerrainGeneration` |
| 387-396 | Crossing ports and `sampleAt` bilinear sampler. | results/ported values | none | constraints + exports | transfer | port order | `ReplayTerrainGeneration` / `ReplayCrossElevationExports` |
| 397-426 | Shared-boundary constraint derivation and canonicalization. | inputs -> constraints | constraints map | generation | transfer | port order; sorted canonicalization | `ReplayTerrainGeneration` |
| 427-443 | Normal-order preliminary generation, reverse-order independent derivation, reproducibility flag and rows. | orders | preliminary maps, constraintMap, flag, rows | generation | transfer | strict three-pass order | `ReplayTerrainGeneration` + artifacts |
| 444-453 | Final normal-order generation and isolated/reverse/randomized fingerprints. | orders, constraints | results, three fingerprint maps | exports | transfer | strict | `ReplayTerrainGeneration` |
| 454-535 | `LakeScope`/`LakeMeasurement` carriers and `lakeScope` computation. | graph/partition/inventory/results | caches | measurement | transfer | cached by lake id | `ReplayLakeMeasurement` |
| 536-610 | `independentlyMeasureLake`: closure, upstream recursion, evidence, balance. | lakeId | caches, in-progress set | exports | transfer | recursion order | `ReplayLakeMeasurement` |
| 611-613 | Lake closure timing. | sorted lakes | closureMs | dependency metrics | transfer | sorted | `ReplayTransferRun.measureClosure` |
| 614-621 | Dependency metric row. | measurement scopes | dependencyMetricRows | - | transfer | - | `ReplayTransferRun.measureClosure` |
| 622-639 | Stitched regional ledger row. | resolved ledgers | stitchedLedgerRows | - | transfer | result map iteration | `ReplayTransferRun.exportStitchedLedger` |
| 640-664 | Auxiliary region rows and determinism. | results | auxiliary rows | - | transfer | sorted region order | `ReplayTransferRun.exportAuxiliaryRegions` |
| 665-720 | Per-lake stitched shoreline and terrain-threshold stitching exports. | results, lakeIds | stitched rows, terrain rows, failures | - | transfer | sorted lake order | `ReplayLakeGeometryExports.exportStitchedShorelines` |
| 721-794 | Shared lake boundary validation. | results | lakeBoundaryRows, failures | - | transfer | sorted result/ lake/neighbor order | `ReplayLakeBoundaryExports` |
| 795-856 | Cross-region elevation validation. | crossingPorts, results | crossElevationRows | - | transfer | sorted port order | `ReplayCrossElevationExports` |
| 857-860 | Parent elevation arrays. | world | two DoubleArrays | region exports | transfer | - | `ReplayTransferRun.exportRegions` |
| 861-1505 | Per-region contract and lake exports (the largest block). | results, partition, graph | ~30 collectors | - | transfer | `results.keys.sorted()` then lake sorted maps | split across export owners |
| 861-891 | Region role, inventory index, regional ledger row, residual failure. | region | resolvedWaterLedgerRows, failures | - | region | sorted keys | `ReplayRegionExports.exportRegionHeader` |
| 892-1059 | Authoritative lake ledger, independent measurement rows, dependency/completeness/source rows, transfer identity and cascade accounting. | lake | 6 lake maps | - | lake | sorted lake map | `ReplayLakeBalanceExports` |
| 1060-1187 | Lake fragment ledger, provenance, parent/child rows, inflow/spillway/connectivity validation. | lake | 5 row lists | - | lake | sorted maps | `ReplayLakeContractExports` |
| 1188-1330 | Footprint, shoreline validation, conditioning, bathymetry, reconciliation, polygon and terrain-threshold segment exports. | lake, shoreline | 8 collectors | - | lake | sorted maps; segment order | `ReplayLakeGeometryExports` |
| 1331-1379 | Lake contract, fragment, provenance, parent/child exports. | lake | 4 collectors | - | lake | sorted maps | `ReplayLakeContractExports` |
| 1380-1409 | Routing-context rows (lake source parents, physical ports, authoritative spatial ports). | region, lake | regionalRoutingContextRows | - | region | sorted | `ReplayRegionExports.exportRoutingContext` |
| 1410-1504 | Transfer expected/discrepancy, route hash, physical state, adaptive route summary, ablations, transit row and failure. | region | state rows, determinism rows, rows, failures | - | region | sorted keys | `ReplayRegionExports` |
| 1506-1510 | Stitched map rendering + phase row. | transfer/results | PNG tree | - | transfer | - | `ReplayTransferRun.renderArtifacts` |
| 1511-1521 | Input fingerprint and atomic checkpoint update. | projection/results | checkpointRows | - | transfer | after rendering | `ReplayTransferRun.renderArtifacts` |
| 1524-1608 | Final file publication for every in-memory collector and README. | collectors | artifact tree | - | process | exact write/close order | `ReplayArtifactPublisher` |

## Captured variables and mutable ownership

- Per-process: 38 in-memory collectors, 9 streamed CSV sinks, checkpoint rows.
- Per-seed: `world`, `resolved`, `graph`, `inventory`, `partition`, `hydrologyConfig`, `transferById`.
- Per-transfer: projection, lake graph scope sets/maps, generation orders, constraint map,
  `results`, three route fingerprint maps, lake scope/measurement caches, `generatedRegionInstances`,
  `generationCountByRegion`.
- Per-lake: cached `LakeScope`/`LakeMeasurement`, exported measurement keys.
- No state is hoisted from per-case to per-seed/process ownership; the AUD-54-01 regression in this
  family came from exactly that hoist and is covered by existing tests.
