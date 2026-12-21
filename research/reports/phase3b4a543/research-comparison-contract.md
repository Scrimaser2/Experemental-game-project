# Research comparison contract

## Comparator

`tools/research/compare_artifacts.py` (repaired in `33f4f222`, legacy alignment in
`c1dba860`). Exit codes: 0 admissible equivalent, 1 valid-tree mismatch, 2 invalid
input/policy/execution. The receipt records the policy SHA-256, both provenance
admission statuses, optional-absent classification, validated sidecars and the exact
difference strings.

## Replay policy

`tools/research/policies/terrain-hierarchy-phase3a2b-replay.json`:

- typed provenance admission of `qualification-checkpoints.csv` against CLI-pinned
  expected revisions (per side), legacy fingerprint 64-hex validation, optional
  candidate `replay-source-identity.json` recomputed independently;
- declared volatile columns only: `elapsed_ms`, `heap_used_bytes`,
  `dependency_closure_ms`;
- `regional-routing-context.csv` keeps a named legacy adaptation (historical rows omit
  one empty field before `annual_volume_m3_y`); the producer was fixed for new runs, and
  any other width deviation is still rejected;
- all other CSV/TSV/JSON/text/gzip/PNG files fail closed: unknown schema, duplicate
  keys, symlinks, traversal and one-sided files are errors or mismatches. Binary
  `.png` files are compared by decoded RGBA pixels with a real decoder.

## Admission invariants

- PASS requires both scientific statuses SUCCESS, both source admissions, identical
  inputs and no unwaived differences; comparator exit 0 alone is not a qualification.
- A malformed or stale receipt after CLI failure never counts (`--out` is removed on
  error).
- Both sides reporting the same wrong revision, `UNKNOWN_REVISION`, a forged SHA, or a
  stale digest are rejected.
- Raw provenance metadata is retained, never overwritten to make the comparison pass.

## Run receipts

Each run keeps its exact command, task, worktree, commit/tree/manifest, start/end, exit,
output root, file count and comparator receipt under `raw/`. Logs captured by shell
redirection in this environment were empty even for successful Gradle executions; this
is recorded honestly and the exit codes are retained in the summary files rather than
presented as captured console output.
