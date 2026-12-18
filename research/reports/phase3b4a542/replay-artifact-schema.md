# Replay artifact schema

Every artifact name, header and row order is unchanged. Families observed in the full reference
run (`research/build/artifacts/phase3b4a542/baseline-full`, 217 files, one directory):

## Streamed per-cell CSV (optionally `.csv.gz`)

`lake-shoreline-segments`, `shoreline-subcell-coverage`, `shoreline-subcell-polygons`,
`lake-conditioning`, `terrain-threshold-shoreline-segments`, `lake-bathymetry-validation`,
`terrain-displacement-budget`, `lake-terrain-reconciliation`,
`terrain-stitched-shoreline-segments`.

## Transfer-level CSV

`transit-replay`, `failure-inventory`, `validation-inventory` (from
`phase3a4a-validation-inventory.csv` when present, otherwise the same UNAVAILABLE row),
`cross-region-elevation`, `lake-contracts`, `regional-lake-fragment-ledger`,
`lake-source-provenance`, `lake-footprint-validation`, `shoreline-geometry-validation`,
`lake-boundary-validation`, `lake-auxiliary-regions`, `lake-auxiliary-determinism`,
`lake-spillway-source-reconstruction`, `lake-stitched-shoreline-segments`,
`lake-stitched-geometry-validation`, `terrain-stitched-geometry-validation`,
`lake-inflow-validation`, `spillway-validation`, `spillway-measurement-validation`
(same rows as spillway-validation), `lake-transfer-identity-validation`,
`cascade-accounting-validation`, `effective-graph-validation`,
`shared-boundary-constraint-validation`, `lake-connectivity`, `lake-parent-l1-destinations`,
`regional-routing-context`, `regional-water-ledger`, `lake-water-ledger`,
`independent-lake-water-ledger`, `lake-measurement-completeness`, `lake-dependency-closure`,
`lake-source-contributions`.

## Fingerprint, telemetry and provenance CSV

`phase-performance` (volatile `elapsed_ms`, `heap_used_bytes`; identity columns exact),
`generation-dependency-metrics` (volatile `dependency_closure_ms`),
`regional-state-fingerprints`, `regional-state-component-fingerprints`,
`determinism-component-differences`, `stitched-water-ledger`,
`qualification-checkpoints` (volatile `source_revision`, exact `input_fingerprint`),
`README.md`.

## Per-transfer diagnostic images and L1 exports

For each transfer `seed-<seed>-raster-<x>-<y>-stitched`:

`stitched.png`, `stitched-original-l1-terrain.png`, `stitched-conditioned-l1-hydrology.png`,
`stitched-conditioning-difference.png`, `stitched-refined-lake-footprint.png`,
`stitched-authoritative-parent-lake-footprint.png`, `stitched-adaptive-refinement-patches.png`,
`stitched-effective-flow.png`, `stitched-lake-bed-correction.png`,
`stitched-lake-inflow-spillway-routes.png`, `stitched-fractional-shoreline-polygons.png`,
`stitched-l1-terrain-and-flow.csv`.

## Publication order

All streamed sinks are closed after the transfer loop and before the remaining in-memory
collectors are written; `lake-water-ledger` is published without an array spread copy of its
sorted rows (same header and row order).
