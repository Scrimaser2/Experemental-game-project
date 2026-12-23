# Campaign-scope wrapper controls (section 7)

Tool: `tools/research/verify_campaign_scope.py`, tests
`tools/research/tests/test_verify_campaign_scope.py`.
Reproduction: `raw/wrapper-controls/reproduce_wrapper_risks.py` (toy trees only, never science).

## Before / after on the same toy corpus

Run against the unmodified `a6c99d6` tool and against this revision's tool
(`raw/wrapper-controls/before.txt`, `after.txt`):

| Risk | Before (`a6c99d6`) | After (5.6) |
|---|---|---|
| W1 admission not applicable | `source_admission=SOURCE_ADMISSION_PASS` | `source_admission=SOURCE_ADMISSION_NOT_APPLICABLE` |
| W2 one repeat deleted on both sides, `units_per_key=2` | `FULL_CAMPAIGN_QUALIFIED`, exit 0, observed units not recorded | `NOT_QUALIFIED`, exit 1, `observed={'reference': 3, 'candidate': 3}` vs expected 4 |
| W3 receipt tampered (`expected_execution_units=999`, `difference_count=88`, invented `reasons`) | `verify-receipt` ACCEPTED | REJECTED: `receipt field 'expected_execution_units' is not reproducible from the actual trees` |
| W4 stale PASS `--out` after invalid input | old `FULL_CAMPAIGN_QUALIFIED` survives | file rewritten with `status: INVALID_INPUT`; no PASS survives |

## What changed

- **Admission is never renamed.** `NOT_APPLICABLE` keeps its own status
  (`SOURCE_ADMISSION_NOT_APPLICABLE`). A plan that declares `require_source_admission: true`
  cannot be fully qualified when admission was not applicable (`test_mandatory_admission_without_admission_block_is_not_qualified`).
- **Expected and observed units are separate.** `derive_corpus` returns the raw rows as well as the
  unique keys; `check_corpus` measures the multiplicity per key; the receipt records
  `expected_execution_units` and per-side `observed_execution_units`; full qualification requires
  equality (`test_units_per_key_requires_observed_repeats`).
- **The receipt is fully recomputed.** `verify_receipt` now re-derives statuses, admission,
  expected/observed units, mode, reasons and every comparator field, and rejects each tampering
  (`test_verify_receipt_rejects_tampered_secondary_fields`).
- **Fail closed on error.** An invalid input with `--out` overwrites the receipt with
  `status: INVALID_INPUT` (`test_invalid_input_rewrites_stale_out`).

## Backward readability of historical evidence

Receipts written before this change have no `observed_execution_units`; `verify-receipt` would
reject them as stale rather than re-publish them as PASS under the new validator. Historical
PASS receipts are therefore readable as *historical evidence with a recorded limitation*, not as
results re-issued by this tool. No past PASS is re-signed.

## No-reproduction note

Nothing failed to reproduce: all four behaviours were observed on the old tool and are closed on
the new one. The fixed controls are toy fixtures, not a re-run of any scientific campaign; the
retained Replay trees were not touched.
