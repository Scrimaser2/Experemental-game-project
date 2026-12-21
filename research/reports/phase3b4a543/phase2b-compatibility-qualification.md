# Phase 2B compatibility qualification

Criterion: Q07. Uses the same staged immutable archive for both sides
(`RECONSTRUCTED_FOR_CHARACTERIZATION`, see `phase2b-archive-recovery.md`).

## Contract

- `N=175`, `CELL=2000.0`, `RANGE=3500.0`, terrain `SIMPLEX_PRODUCTION_CALIBRATED`,
  climate `CONTROLLED`, coefficient `0.77466691f`, routing `PRODUCTION_D8`.
- Exact 200 parsed seeds, control seed 24301 included.
- Original tolerance `max(1e-3, abs(expected)*1e-8)` unchanged; this is a
  compatibility contract, not a raw-bit D-infinity comparison.

## Executions

| Side | Revision | Command | Exit | Scientific rows | Fails |
|---|---|---|---:|---:|---:|
| Independent reference | `1790b30` | `./gradlew :core:terrainPhase2BCompatibility -PresearchArgs="--out=<task-owned>"` | **1** | 350,017 | 0 |
| Final candidate | `c1dba86` | same command | **0** | 350,017 | 0 |

Reference exit 1 is the retained original failure: after writing all scientific rows
and `input-hashes.csv`, the manifest stage reads the stale path
`core/src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2BCompatibilityResearch.kt`
(FileNotFoundException). It is reported as a failure of that provenance field, not as a
scientific failure and not as a pass. The candidate has the 5.4.1 corrected path and
writes `manifest.json` with `status=PASS`, `seedCount=200`, `checkCount=350017`,
`failureCount=0`.

Per-category check counts: basins 124,662; depressions 62,331; lakes 161,224;
hydrology-validation 1,400; river-network 400.

## Equality

`phase-2b-e-d8-compatibility.csv` (SHA-256 `894f2dac0809f2aa658b5a11c227c079b08a34a832706b6a020dc0b8d6ec1de2`)
and `input-hashes.csv` (`556b98417db1646f58945da545e9d3ae31070133d612c6f39d0b172beefb9d36`)
are byte-identical between the independent reference and the candidate. This proves
the candidate does not diverge from the independent pre-5.4 implementation on this
contract; it does not authenticate the archive historically.

## Residual

Historical A08/A14 authentication stays unproved until an authentic archive is
provided. The 200-seed requirement was not weakened to manufacture a COMPLETE.
