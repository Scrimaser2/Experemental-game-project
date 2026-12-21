# Comparator remediation and negative controls (AUD-542-02)

## Reproduced original defects

Original executable and policy were extracted without touching any worktree:

```
git show ecc5450:tools/research/compare_artifacts.py > probes/compare_artifacts-original.py
git show ecc5450:tools/research/policies/terrain-hierarchy-phase3a2b-replay.json > probes/replay-policy-original.json
git hash-object …  -> fdc604439abaeb2ce76bda6e8c6901f8896f3931 (matches pinned blob)
                      f12acef3f276ce99c46346cb01e5730114a45a48 (matches pinned blob)
```

`probes/run_probes.py` created fresh isolated directories, deleted/unique-named each
receipt before invocation, and recorded stdout, stderr, exit and receipt. All eight
original exits were reproduced exactly (`probes/receipts-original.json`):

| ID | Original exit | Defect |
|---|---:|---|
| C-AUD-01 | 1 | legitimate distinct revision token treated as numeric telemetry and rejected |
| C-AUD-02 | 0 | identical `FORGED` revision accepted |
| C-AUD-03 | 0 | identical `UNKNOWN_REVISION` accepted |
| C-AUD-04 | 0 | identical malformed CSV width accepted |
| C-AUD-05 | 0 | identical non-numeric `elapsed_ms` accepted |
| C-AUD-06 | 0 | deterministic `value` change ignored by values-only row filter (empty suffix matched everything) |
| C-AUD-07 | 0 | unknown policy key silently accepted |
| C-AUD-08 | 1 | deterministic `status` change rejected (regression guard) |

## Repairs (commit `33f4f222`, policy `terrain-hierarchy-phase3a2b-replay.json`)

- Equality no longer skips validation: header/row shape is validated on both sides
  against the declared header, duplicate headers and malformed quoting are errors.
- Volatile cells are typed on both sides even when equal: finite numeric or declared
  sentinel (NaN/Inf rejected). `source_revision` is admission metadata, not numeric
  telemetry.
- Row filter: a missing selector no longer means an empty suffix matching every row;
  `value_suffix: ""` is rejected at policy validation; `mode: all` is explicit; when
  `values` is declared the documented semantics is union with suffix/prefix; otherwise
  suffix and prefix must both match; a row is volatile only when **both sides** classify
  it volatile.
- Policy schema is strict: unknown top-level/rule/nested keys, duplicate JSON keys,
  wrong types, empty selectors, unsupported types and invalid regexes are rejected.
  `row_count_volatile` is only admitted when every column is declared volatile, and its
  rows are typed. All five registered policies validate.
- Side-specific provenance admission (`provenance_admission`): the checkpoint
  `source_revision` must equal the CLI-pinned expected revision for that side (never an
  artifact-declared value), the legacy fingerprint must be a 64-hex digest, and the
  candidate's `replay-source-identity.json` sidecar is independently recomputed
  (schema v2, commit/tree, clean verified status, unique sorted paths, per-entry
  sha256, canonical manifest digest). Equal wrong values on both sides are rejected.
  A legacy reference without the sidecar is classified as `optional_absent`, not
  silently ignored.
- Receipt: records policy SHA-256, both provenance admissions, optional-absent
  classification and validated sidecars; a failed run deletes any stale `--out` receipt.

## New behavior on the same probes (`probes/receipts-new.json`)

| ID | New exit | Reason |
|---|---:|---|
| C-AUD-01 | 2 | toy `abc` legacy fingerprint is not a SHA-256 digest (a separate positive control with real identities is CMP17) |
| C-AUD-02 | 2 | `FORGED` != expected reference revision |
| C-AUD-03 | 2 | `UNKNOWN_REVISION` != expected reference revision |
| C-AUD-04 | 1 | reference row 1 has 2 fields, header declares 3 |
| C-AUD-05 | 1 | volatile `elapsed_ms` token `FAKE` is not finite numeric |
| C-AUD-06 | 1 | deterministic `value` mismatch |
| C-AUD-07 | 2 | policy rule has unknown key `unrecognized_option` |
| C-AUD-08 | 1 | deterministic `status` mismatch |

The exact C-AUD-01 toy cannot be a positive under the strict scheme because `abc/def`
are placeholders, not identities; `CMP17` proves the intended positive case with
independently valid identities instead of loosening digest validation.

## Regression suite

`tools/research/tests/test_compare_artifacts.py`: original 16 comparator controls
retained by ID (CMP01–CMP16) plus CMP17–CMP26 (10 new), 31 tests total with
`test_harness_identity.py`, all passing. New controls cover: positive distinct
provenance, the eight audit probes, values-only/suffix/union/empty-selector semantics,
unknown and duplicate policy keys, swapped expectations, missing sidecar, forged
manifest, dirty sidecar, header shape, typed volatile edges, row-count-volatile
admission and stale-receipt removal.
