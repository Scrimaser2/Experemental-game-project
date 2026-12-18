# Source metrics

## Before (phase start, `c948725`)

| Metric | Value |
|---|---|
| Physical lines, `TerrainHierarchyPhase3A2bReplay.kt` | 2,309 |
| Top-level declarations in the file | one object, one top-level helper |
| `main` physical span | 1,504 lines (106-1609) |
| `main` Detekt LOC (CR-060) | 1,221 |
| `main` cyclomatic complexity (CR-050) | 533 (max 15) |
| `main` cognitive complexity (CR-056) | 526 (max 15) |
| `main` nested block depth (CR-067) | exceeded |
| Object size (CR-066) | exceeded 300-line LargeClass threshold |
| Other findings | 15 (CR-051..055, 057..059, 061..065, 068, 069) |

## After (5.4.2 candidate)

- Entrypoint `TerrainHierarchyPhase3A2bReplay.kt`: **48 lines**, containing `main` (1 line of
  delegation), the two hash delegations, the fingerprint data class and the composite
  fingerprint method.
- 25 new research-only files in `com.dungeonMaster.terrainresearch`.
- Total decomposition LOC: **4,114 physical lines across 26 files** (25 collaborators +
  entrypoint; the 48-line entrypoint is included, 4,066 lines are new collaborator files).
  This is a net line increase: no reduction is claimed by hiding collaborator LOC.
- 193 declared functions across the 26 files (counted from declarations, including helpers).
- Longest measured function span after decomposition: 50 lines
  (`ReplayHashes.writeResultLakeShorelines`, `ReplayLakeMeasurement.computeLakeScope`);
  next 45 (`ReplayMapArtifacts.renderCellsAndCsv`).
- Every class body is under the configured 300-line LargeClass threshold and every object has
  fewer than 20 functions; Detekt with the unchanged configuration reports **zero** findings.

## Former worst declarations after decomposition

| Original finding | New owner(s) | Split |
|---|---|---|
| CR-050/056/060/067 `main` | `ReplayDriver`, `ReplayTransferRun`, `ReplaySeedRun` | 193 functions; orchestrator `run` methods are 8-22 lines |
| CR-052/059 `hashResult` | `ReplayHashes` | 9 contiguous record writers |
| CR-053/064 `hashResultComponents` | `ReplayComponentHashes`, `ReplayNetworkComponentHashes` | 7 component builders plus record helpers |
| CR-054/065 `hashContract` | `ReplayContractHash` | 5 contiguous append helpers |
| CR-051/057 `stitchLakeShoreline` | `ReplayShorelineStitcher` | 5 helpers |
| CR-055/058/062/068 `writeL1LayerArtifacts` | `ReplayMapArtifacts` (`L1LayerCanvas`) | 9 methods |
| CR-061 `independentlyMeasureLake` | `ReplayLakeMeasurement` | scope/measurement/evidence helpers |
| CR-063 `lakeScope` | `ReplayLakeMeasurement` | scope builder plus external-inflow helper |
| CR-066 LargeClass | 26 files | every class within thresholds |
| CR-069 spread operator | `ReplayArtifacts` | header plus sorted rows concatenated without an array spread |

Exact function-level Detekt values for passing declarations are not exported by this Detekt
configuration; the table above uses measured physical spans and the unchanged configured
thresholds, and the zero-finding result is the authoritative static evidence.
