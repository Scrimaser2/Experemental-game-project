# Replay differential characterization

Method: run the actual `:core:terrainHierarchyPhase3A2bReplay` entrypoint on identical
source-defined inputs before and after the decomposition, with isolated output directories, and
compare the complete relative path inventory with `tools/research/compare_artifacts.py` under
`tools/research/policies/terrain-hierarchy-phase3a2b-replay.json`. Only source-defined telemetry
columns are volatile; every deterministic field, row order, digest, PNG pixel and gzip payload is
exact. No tolerance was added.

## Pre-change reference

`research/build/artifacts/phase3b4a542/baseline-full` - full default corpus (all 14 source
cases, one combined invocation at `c948725`), 217 files, 7.3 GB.

## Checkpoint comparisons (single case `24301:27905:28079`, 62 artifacts)

| Checkpoint | Source state | Result | Receipt |
|---|---|---|---|
| CP1 (helpers extracted) | working tree | EQUIVALENT, exit 0 | `diff -rq` empty except `phase-performance.csv` and `generation-dependency-metrics.csv` (timing columns) |
| CP2 (measurement/artifacts/generation/scope/orchestration) | working tree | EQUIVALENT, exit 0 | same two timing-only differences |
| CP3 (finding closure and final class splits) | working tree | EQUIVALENT, exit 0 | `raw/comparisons/cmp-replay-single-case-checkpoint3.json` |

Per-file SHA-256 inventory is retained in the comparator receipt; e.g. the 8.7 MB stitched L1 CSV
`210ddec06180d76dc15bc9c296b1eebacb223b37abb07648cce07782fdb8a601` and every PNG are identical.

## Compressed streamed-CSV mode

Single case `24301:27905:28079` with `-PcompressedResearchArtifacts=true` (61 artifacts,
nine `.csv.gz` streamed families):

- Reference: clean `c948725` worktree, exit 0.
- Candidate: clean implementation worktree, exit 0; the exact comparator receipt was produced
  from the same candidate tree applied uncommitted at the reference HEAD, so the recorded
  `source_revision` provenance is identical and every deterministic field remains exact.
- Result: **EQUIVALENT, exit 0** (`raw/comparisons/cmp-replay-gzip.json`).

## Full-corpus comparison

First full comparison (217 files per side; receipt preserved as
`raw/comparisons/cmp-replay-full-first-mismatch.json`) found exactly three deterministic
differences, all for lake 61 in case `24301:26505:26679`, region `10,17`:

- `spillway-validation.csv` / `spillway-measurement-validation.csv` row 36:
  `independent_measurement_status` expected `INCOMPLETE_MEASUREMENT_SCOPE`, observed
  `INDEPENDENT_MEASUREMENT_UNAVAILABLE`.
- `failure-inventory.csv` row 81: status expected `INCOMPLETE_MEASUREMENT_SCOPE`, observed
  `OUTLET_NOT_LOCAL`.

Root cause: the original code lazily measures every lake in `regionalLakes` before its
spillway export, populating the measurement cache; the decomposed spillway export read only
the cache and missed lakes first encountered outside the closure set. Fix:
`ReplayLakeSpillwayExports` now calls `measurement(lakeId)` before reading the balance
(original semantics). The diverging single case then compares **EQUIVALENT, exit 0**
(`raw/comparisons/cmp-replay-single26505.json`), as does the gzip case on the fixed tree
(`raw/comparisons/cmp-replay-gzip.json`).

Final full-corpus receipt on the fixed tree: **EQUIVALENT, exit 0**
(`raw/comparisons/cmp-replay-full.json`, log `raw/logs/cmp-replay-full.log`). Both trees
contain 217 files. Byte-wise, only `phase-performance.csv` and
`generation-dependency-metrics.csv` differ, solely in the declared volatile timing columns;
every deterministic CSV row, digest, PNG pixel, checkpoint fingerprint and the
`source_revision` provenance token are identical. Reference tree digest
`469a5bfc2ae67595935858c2f5983408a4260c605d0122bfd40444197f61bfd4` (7,767,699,046 bytes);
candidate tree digest `c9dc379c724791626c0e0124a4feda0b772813c03734bcacdd8bb46f03ca1b3b`
(7,767,699,150 bytes). Per-file inventories are retained in the receipt and in
`raw/comparisons/baseline-full-inventory.json`; see `raw/comparisons/external-inventory.json`
for regeneration commands and availability.

The first full-comparison attempt was terminated by the harness 1,800-second shell timeout
with no receipt and no mismatch reported; it was rerun with a larger time budget. The timeout
is an execution-budget artifact, not a comparator result.
