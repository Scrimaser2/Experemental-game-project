# Research comparison contract

Every compared run in this continuation has:

- two independently generated output trees (reference `1790b30`, candidate this continuation);
- an explicit policy file under `tools/research/policies/` declaring, per artifact family,
  the format type, deterministic fields, volatile fields, and the reason;
- exact commands, options and seeds recorded in `research-execution-matrix.csv` and the raw logs;
- actual exit status captured in the raw log;
- explicit reference/candidate source revisions (see `baseline-revisions.md`).

## Comparator

`tools/research/compare_artifacts.py` (stdlib only, verification-only, not a production dependency):

- recursive inventory of both trees by path/size/SHA-256; symlinks, path traversal and
  non-regular entries are rejected; missing or unexpected files fail;
- unknown file families or policy fields fail closed (exit 2 or MISMATCH);
- CSV/TSV: header, column order, physical row order, row count, raw tokens, blank vs zero,
  signed zero, quoted fields; declared volatile columns are still required to be
  numeric or declared sentinels; headerless schemas require explicit column names;
- JSON/JSONL: strict parsing, duplicate-key rejection, key set and ordering, distinct
  null/empty/missing, lexical number preservation; only predeclared volatile paths differ;
- text: line-by-line with narrow predeclared regex substitutions; whole sections are never dropped;
- gzip: full stream to EOF with CRC/length verification via zlib, then the declared inner schema;
- PNG: decoded dimensions and canonical RGBA bytes (ImageMagick decoder when available,
  stdlib decoder otherwise), raw PNG hash kept in the inventory;
- exit codes: 0 equivalent, 1 mismatch, 2 error.

## Volatility policy

Timing, PID, JVM timestamps, heap/GC/CPU/JIT/RSS samples and revision metadata are volatile.
Their structure, keys, units, sentinels (`-1`) and per-run provenance remain validated; summaries
are recomputed from raw samples independently. Scientific metrics, statuses, fingerprints,
case sets, warmup boundaries and row identities are never normalized. Policies were fixed before
examining candidate differences and were only extended when the comparator reported a value
that the source defines as runtime telemetry (`tools/research/policies/*.json`).

## Evidence

Per-run raw logs: `raw/logs/`. Machine-readable comparator results: `raw/comparisons/`.
Execution matrix: `research-execution-matrix.csv`.
