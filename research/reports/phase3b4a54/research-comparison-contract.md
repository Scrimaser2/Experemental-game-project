# Research comparison contract (declared before candidate edits, Checkpoint A)

Rules (prompt §6 A3):
- Compare ALL generated artifacts per declared run; reject missing/unexpected files, rows, duplicates, schema/order changes, unclassified differences.
- CSV/TSV: raw-byte compare when deterministic; header/schema/row order, delimiter/quoting, blank vs null vs zero, raw numeric tokens. No global epsilon; raw float/double bits for in-memory exact comparisons; existing tolerances only where original assertion allows.
- JSON/manifests: schema/version/keys/order/null distinctions exact; revision/implementation-hash/machine fields reported truthfully and separately (never blanket-deleted); production source digest must stay identical, research digest may legitimately change.
- Markdown: section order/labels/statuses/metrics/rounding exact; timing/provenance sections identified by explicit schema only.
- PNG: dimensions + decoded RGBA/ARGB pixel digest + raw byte hash; different pixel = discrepancy.
- Benchmarks: deterministic structure compared exactly; timing/CPU/RSS/GC/JIT/PID volatile — validated per-run internally, never byte-compared, never used for perf claims in this phase. Sentinel `-1` preserved.

Comparator sensitivity controls (isolated fixtures in verification, not scientific artifacts): changed numeric token, deleted row, reordered rows, blank/null change, header change, status change, corrupted gzip, changed pixel; plus positive control for declared volatile field. A field unknown to the comparator is an error until characterized. See `artifact-schema-inventory.csv` (per-runner emitted files) and `research-artifact-comparison.md` (results).
