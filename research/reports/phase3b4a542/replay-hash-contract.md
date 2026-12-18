# Replay hash and fingerprint contract

Three compatibility interfaces live on `TerrainHierarchyPhase3A2bReplay` and are consumed by
tests, Stage C replay and benchmark support:

- `hashResult(result): String` - whole regional state.
- `hashResultComponents(result, seed, hydrologyConfig, config): Map<String, String>` - seven
  named component digests.
- `regionalStateFingerprint(...): RegionalStateFingerprint` - composite v2 fingerprint
  (`regional-physical-state-v2|seed|wholeStateHash` then each `component|hash` in sorted order).
- `hashContract(contract, spatialHash): String` (internal, Replay-only) - regional hydrology
  contract digest.

All use SHA-256. Floating values are converted with `Double.toBits()` (raw IEEE-754 bits), never
decimal formatting. Map traversal is either the map's existing order or `toSortedMap()`; arrays
are traversed by ascending index.

## Whole-state digest record grammar (order is the contract)

`HDR|region|boundsBits|cellSize|width|height|status|graphIdentity`, downstream int32 array,
parent/original elevation doubles, precipitation/losses/local-runoff doubles, sorted physical
source parents, conditioned elevation, accumulation, node residual bits, actual then expected
port flow bits, sorted terminals/rivers/inherited rivers, routing anchors, expected terminals,
mandatory downstream, parent-to-child, imported child/transfer flows, lake terminal inflow,
lake inflow, resolved water ledger, physical ports (sorted by crossing id then direction),
transit cells, typed adaptive routes and vertices, shared boundary elevations, logical
destinations, spillway outflows with outlet child/node, refined footprints and L1 coverage,
adaptive patches/nodes/source contributions/connectors, adaptive flow paths, regional lake graph,
lake shorelines (header, wet cells, coverage, polygons, bed, bathymetry audit, terrain
reconciliation, terrain flood measurement, segments).

## Component digests

`component=<name>;schema=regional-state-v1` followed by newline-terminated records:
`run_identity`, `terrain_and_sources`, `drainage_and_destinations`,
`physical_ports_and_connectors`, `adaptive_refinement`, `lake_network_and_transfers`,
`lake_geometry_and_bathymetry`.

## Contract digest

`spatialHash|region|seed|generatorVersion|authoritativeGraphIdentity|budgets`, then `X|`
physical boundary constraints, `C|` parent cells, `S|` physical terms, `L|` lake surfaces,
`W|` spillway geometry, `A|` accounting transfers, `RL|`/`RF|`/`RP|`/`RAC|`/`RROUTE|`/`RI|`/
`RA|`/`RCI|`/`RCO|`/`REI|`/`REO|`/`RU|`/`RD|` regional lake records, `FP|`/`FPA|`/`FPO|`/`FPL1|`
footprints.

## Preservation evidence

- The digest code was moved verbatim; only contiguous record groups were split into methods that
  append the same records in the same order (`ReplayHashes`, `ReplayComponentHashes`,
  `ReplayNetworkComponentHashes`, `ReplayContractHash`).
- The real replay differential (see `replay-differential-characterization.md`) compares complete
  artifact trees. `qualification-checkpoints.csv` contains `input_fingerprint`, a SHA-256 over
  the projection hash and every region's `hashResult`; it is byte-identical to the baseline.
  `regional-state-fingerprints.csv`, `regional-state-component-fingerprints.csv` and
  `determinism-component-differences.csv` are byte-identical as well.
- Existing mutation tests (`RegionalLakeContractTest`) still detect coverage, bed and source
  changes in both the whole hash and the relevant components.
- New characterization tests pin exact digest values, CSV quoting and stitcher geometry
  (`ReplayDecompositionCharacterizationTest`).
