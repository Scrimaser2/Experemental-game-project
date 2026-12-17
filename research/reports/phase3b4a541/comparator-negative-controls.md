# Comparator negative controls

Executable controls in `tools/research/tests/test_compare_artifacts.py`
(`python3 -m unittest discover -s tools/research/tests -v`): **21 tests, OK** (17 CMP controls +
4 harness-identity controls). Each negative control requires a nonzero exit and an
informative first-difference record.

| ID | Control | Result |
|---|---|---|
| CMP01 | Identical tree accepted, including gzip with different metadata and PNG | PASS |
| CMP02 | Single deterministic numeric token changed | PASS (rejected) |
| CMP03 | One row removed; one unexpected row added | PASS (both rejected) |
| CMP04 | Row order changed | PASS (rejected) |
| CMP05 | Duplicate key/row introduced | PASS (rejected) |
| CMP06 | Blank/null/zero and signed-zero distinction changed | PASS (rejected) |
| CMP07 | Header, column order or schema version changed | PASS (rejected) |
| CMP08 | Restricted/failure status changed to PASS | PASS (rejected) |
| CMP09 | Missing or unexpected artifact | PASS (rejected) |
| CMP10 | Corrupt/truncated gzip and missing decompressed row | PASS (rejected) |
| CMP11 | One decoded pixel or alpha changed; dimension change | PASS (rejected) |
| CMP12 | JSON duplicate key or unknown field | PASS (rejected) |
| CMP13 | Unknown volatile selector / invalid policy / empty input tree | PASS (exit 2) |
| CMP14 | Declared timing value change accepted; omitted field or non-numeric volatile token rejected | PASS |
| CMP15 | Deterministic metric altered inside a mixed volatile section | PASS (rejected) |
| CMP16 | Wrong implementation digest rejected, volatile revision accepted | PASS |

## Real artifact smoke comparison

The comparator consumed actual runner output trees (not only synthetic fixtures) for
TerrainResearch, Phase 2F, Noise, Resolution, Hierarchy 3A/3A1/3A1b/3A2, TopologyAudit,
StageC replay, RegionalPartitionQualification, Flow, FlowPerformance, FlowScaling and the
3A.4b runtime benchmark. See `research-execution-matrix.csv`.

## Limitations

- PNG decoding prefers the host ImageMagick decoder (7.1.2) for speed; the stdlib decoder
  fallback supports non-interlaced 8-bit PNG color types 0/2/3/4/6 only. Interlaced or
  16-bit PNG would be rejected loudly, not compared approximately.
- The comparator is a verification tool; it is not a production dependency and no new
  external dependency was introduced (stdlib only, optional host `magick`).
