# Research artifact comparison

## Revalidation of the historical 5.4.2 full trees with the repaired comparator

The 5.4.2 full artifact trees still exist as ignored owner build output
(`research/build/artifacts/phase3b4a542/{baseline-full,candidate-full}`, 217 files /
7.2 GB each). They were re-read with the repaired comparator under a documented
historical-revalidation policy (identical file rules; provenance admission requires
each side's recorded revision `c948725…` and no v2 sidecar because the historical run
predates it). Nothing in the trees was modified.

Result: **MISMATCH**, differences limited to exactly the three documented
deterministic lake-61 rows:

| File | Row | Reference | Candidate |
|---|---:|---|---|
| `failure-inventory.csv` | 81 | `INCOMPLETE_MEASUREMENT_SCOPE` | `OUTLET_NOT_LOCAL` |
| `spillway-measurement-validation.csv` | 36 | `INCOMPLETE_MEASUREMENT_SCOPE` | `INDEPENDENT_MEASUREMENT_UNAVAILABLE` |
| `spillway-validation.csv` | 36 | `INCOMPLETE_MEASUREMENT_SCOPE` | `INDEPENDENT_MEASUREMENT_UNAVAILABLE` |

This independently reproduces the 5.4.2 recorded first mismatch on the actual old
trees and confirms that the lazy-measurement correction was scientifically necessary.
It also shows the repaired comparator detects real deterministic differences that the
old acceptance path could hide. No other scientific difference was found across the
217 files. These trees predate the correction; they are not used to close Q04 - the
fresh clean-revision runs in `replay-clean-revision-characterization.md` are.

Receipt: `receipts/cmp-542-full-revalidated.json`.

## Fresh Replay pair

See `replay-clean-revision-characterization.md` (full 14-case corpus, gzip and
lake-61) for the clean-commit comparison.
