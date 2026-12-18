# Comparator negative controls

## Existing self-tests (unchanged comparator)

`python3 -m unittest discover -s tools/research/tests -v`: **21 tests OK** (17 comparator
controls CMP01-CMP16 plus harness identity controls, and 4 identity controls as inventoried by
5.4.1). No existing policy was weakened.

## New Replay policy

`tools/research/policies/terrain-hierarchy-phase3a2b-replay.json`:

- `phase-performance.csv`: volatile `elapsed_ms`, `heap_used_bytes` only.
- `generation-dependency-metrics.csv`: volatile `dependency_closure_ms` only.
- `qualification-checkpoints.csv`: volatile `source_revision` with the reference revision
  declared as a sentinel (the exact `input_fingerprint` stays exact); the comparator receipt
  retains both raw provenance tokens.
- `**/*.csv.gz`: type `gzip` with `inner: csv` (complete stream CRC/length verified, inner
  schema compared).
- All other CSV exact; `.csv.gz` decoded as gzip CSV; PNG decoded and compared by canonical
  RGBA bytes and dimensions; Markdown compared line by line.

## Real Replay artifact controls

`raw/comparisons/replay_negative_controls.py` derives every control from real files of the
24301:27905:28079 reference tree. Log: `raw/comparisons/replay-negative-controls.log`.

| Control | Expected | Actual exit | First difference |
|---|---|---:|---|
| Identical trees (positive) | accept | 0 | `EQUIVALENT` |
| Changed deterministic token | reject | 1 | `transit-replay.csv: row 0 column seed mismatch expected='24301' observed='24302'` |
| Reordered record | reject | 1 | `transit-replay.csv: row 0 column region mismatch` |
| Missing file | reject | 1 | `lake-boundary-validation.csv: missing in candidate` |
| Extra file | reject | 1 | `unexpected.csv: unexpected in candidate` |
| Changed PNG pixel | reject | 1 | `PNG first differing pixel x=0 y=0` with RGBA values |
| Changed volatile `elapsed_ms` | accept | 0 | `EQUIVALENT` |
| Changed deterministic `stage` column | reject | 1 | `phase-performance.csv: row 0 column stage mismatch` |
| Empty candidate tree | reject | 2 | `ERROR: input tree missing or not a directory` |
| Invalid policy type | reject | 1 | `unsupported policy type 'no-such-type'` |

All ten controls behaved as expected. The permitted volatile change is accepted while a
deterministic change in the same file is rejected.

## Real Replay differential receipt

`raw/comparisons/cmp-replay-single-case-checkpoint3.json` records the full single-case
comparison (`EQUIVALENT`, exit 0) over 62 artifacts including PNG and the 8.7 MB L1 CSV.
