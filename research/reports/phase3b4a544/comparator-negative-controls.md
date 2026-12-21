# Comparator negative controls and regression suite

Date: 2026-12-21. Tool: `tools/research/compare_artifacts.py`.

## Suite

`python3 -m unittest discover -s tools/research/tests` runs 43 tests:

- `test_compare_artifacts.py`: 39 controls, CMP01–CMP16 unchanged, CMP17–CMP26
  retained and migrated where the old contract changed, plus AUD-543 controls for
  P01–P09 and the focused cases below;
- `test_harness_identity.py`: 4 controls.

The 31 pre-existing research test identities are retained (27 comparator + 4 harness
identity); no earlier test was deleted.

## AUD-543 controls

| Control | Asserts |
|---|---|
| P01 positive | genuine distinct per-side revisions + valid v2 candidate sidecar accepted; reference legacy fingerprint explicitly `FORMAT_ONLY`, candidate `MATCHED_SIDECAR` |
| P02/P03 | missing checkpoint on both sides and on one side rejects; sidecar alone cannot substitute |
| P04 | empty sidecar with revisions only rejects (independent tree/manifest pins mandatory) |
| P05 | pinned empty sidecar rejects (negative control retained) |
| P06/P07 | non-legacy short rows are never padded, one-sided or two-sided |
| P08 | `provenance_columns` without a matching admission is rejected at policy validation |
| P09 | malformed `source_scope` and `worktree_status_sha256` reject |
| sidecar path | required sidecar absent, nested/misplaced and duplicated all reject |
| pin independence | correct commit but wrong tree rejects; same file SHA field with different declared digest rejects against the pin |
| legacy linkage | checkpoint legacy fingerprint different from the sidecar's rejects |
| diagnostic | `--admission-mode diagnostic` yields `qualification_status=NOT_QUALIFIED`, admission `DIAGNOSTIC`, never a clean PASS |
| bound provenance | a bound admitted column is skipped only after successful admission; an extra non-admitted provenance column rejects |
| real mutation | a one-token science change under a valid admitted pair is a MISMATCH (exit 1) |
| policy registry | every registered policy validates under the new schema (5 files) |

## Exit contract

`0` equivalent (and, for admission policies, `qualification_status=QUALIFIED`
unless diagnostic), `1` mismatch, `2` invalid input/admission/policy. Admission
failures never print EQUIVALENT and never leave a stale `--out` receipt.

## Honest limitations

These are tool controls with toy or retained inputs; they demonstrate comparator
behavior, not new scientific truth. The repaired comparator revalidates the retained
Replay evidence separately (`replay-clean-revalidation.md`).
