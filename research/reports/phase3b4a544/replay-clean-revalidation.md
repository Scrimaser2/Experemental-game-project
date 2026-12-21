# Replay clean revalidation (full and gzip)

Date: 2026-12-21. Retained 5.4.3 Replay trees revalidated with the repaired
comparator and the migrated Replay policy on `9af7231`. Reference `c948725`,
candidate `c1dba86`; exact pins: trees `61af670d…`/`eca24db0…`, source manifests
`91f21782…`/`a9d38574…`. Receipts: `raw/comparisons/replay-full.json`,
`raw/comparisons/replay-gzip.json`.

## Results

| Mode | Cases | Common science files | Admission | Normalized differences |
|---|---:|---:|---|---:|
| full | 14 | 217 (+ candidate sidecar) | PASS, `QUALIFIED` | 0 |
| gzip | 1 (`24301:27905:28079`) | 61 (+ candidate sidecar) | PASS, `QUALIFIED` | 0 |

Both runs: checkpoint rows 14 (full) / 1 (gzip) equal the unique transfer scope of
`transit-replay.csv` on each side; the candidate v2 sidecar was fully validated
(4,128 files, scope `git-tracked-all-v1`, manifest
`a9d3857412e7a105be81bfb6a7be5c10f9df17d8d853efa6902aced973434974`, clean status
SHA `e3b0c442…`); the reference is admitted as a legacy external identity by
revision/tree/manifest pins with its legacy fingerprint explicitly `FORMAT_ONLY`,
while the candidate legacy fingerprint is `MATCHED_SIDECAR`.

## Raw versus normalized differences

Four raw byte differences exist on both modes, and they are not only timing:

1. `generation-dependency-metrics.csv` - timing column (declared volatile);
2. `phase-performance.csv` - timing/heap columns (declared volatile);
3. `qualification-checkpoints.csv` - side-specific `source_revision` and legacy
   provenance (admitted per side, skipped only after admission);
4. `regional-routing-context.csv` - the historical LAKE_SOURCE_PARENT row migration
   (reference 858 rows in gzip / 25,674 rows in full normalized; candidate 0).

Science equality is the normalized result (0 differences), with every scientific
fingerprint kept. The old first-mismatch diagnostic (`cmp-542-full-revalidated.json`,
3 known differences incl. lake-61 `INCOMPLETE_MEASUREMENT_SCOPE`) is preserved and is
not promoted to admission. Direct branch tests
`INCOMPLETE_MEASUREMENT_SCOPE` (RegionalLakeContractTest) and `MISSING_TRANSFER`
(ReplayDecompositionCharacterizationTest) pass in the fresh researchTest run.

## Resource note

The full comparison is dominated by the 2 GB shoreline CSV; it completed as an
actual run (exit 0, EQUIVALENT) and its receipt is retained. No timeout or OOM is
claimed or hidden.
