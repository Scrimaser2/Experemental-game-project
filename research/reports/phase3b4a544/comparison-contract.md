# Research comparison contract

Date: 2026-12-21. Tool: `tools/research/compare_artifacts.py`; policy registry
`tools/research/policies/*.json`.

## Supported artifact types

`csv`, `tsv`, `json`, `jsonl`, `text`, `properties`, `gzip` (with `inner`),
`gzip-csv`, `png`, `exact`.

- unknown files or fields fail closed; every file in either tree must match a rule;
- CSV/TSV: header equality, duplicate-header rejection, strict quoting, per-row width
  validated on both sides even when rows are equal;
- volatile columns: only values declared volatile are skipped, and they are still
  typed on both sides (finite numeric or a declared sentinel; NaN/Infinity reject);
- `volatile_row_filter`: a row is volatile only when BOTH sides classify it
  volatile; `values` is a union with suffix/prefix when declared, otherwise suffix
  and prefix must both match; empty selectors are rejected at policy validation;
- JSON/JSONL: strict UTF-8, duplicate keys rejected, only declared volatile paths
  are masked;
- text: only declared line regexes are masked; properties: only declared volatile
  keys may differ in value but must be present on both sides;
- gzip: CRC and trailing-data strictness, decompressed payload compared by the
  declared inner type;
- PNG: decoded RGBA compared (dimensions first, then first differing pixel);
- `exact`: bytes.

## Policy validation

Unknown top-level/rule/filter/join/admission/adapter keys reject. Types, regexes,
selectors, `row_count_volatile` (only when every column is volatile),
`join_middle_column`, `optional` (evidence JSON only), provenance-column binding
and the legacy adapter are validated. All five registered policies validate.

## Exit codes

| Exit | Meaning |
|---:|---|
| 0 | equivalent (for admission policies, `qualification_status=QUALIFIED` unless the mode is diagnostic) |
| 1 | scientific mismatch |
| 2 | invalid input, policy or admission failure |

A diagnostic run may be equivalent but is labelled `DIAGNOSTIC: NOT QUALIFIED`; a
failed run never leaves a stale `--out` receipt and never prints EQUIVALENT.

## Receipt

Records policy SHA-256, per-side source admission (checkpoint/sidecar paths, rows,
transfer scope, identity class, legacy fingerprint status, validated sidecar
fields), raw byte differences, normalized differences, optional-absent evidence and
`qualification_status`. Reference and candidate are recorded separately.
