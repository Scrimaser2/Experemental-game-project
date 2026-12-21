# AUD-544-01 remediation: strict campaign-scope admission

Date: 2026-12-21. Candidate source `ab7f2878fd8e444af5d5cd47a959b20c7770a330`
(research source identical to `9af7231`, the 5.4.4 implementation).
The 5.4.4 evidence directory `research/reports/phase3b4a544/` is immutable and was
not edited; this supplement is the continuation record.

## 1. The demonstrated gap

`compare_artifacts.py` validates, per side, the checkpoint/sidecar source identity
and then compares the two trees. In `validate_checkpoint` the transfer column is
optional, and corpus comparison happens only when `transit-replay.csv` exists. Two
identically incomplete sides with valid pins therefore receive the same
`qualification_status = QUALIFIED` as a complete campaign. `QUALIFIED` means
"source-admitted and equivalent", not "the expected campaign corpus was executed".

Reproduced on the actual repaired comparator
(`raw/probes/aud544-probe-receipts.json`, script
`verification-scripts/run_aud544_probes.py`, existing P01 fixture from
`run_aud543_probes.py` with the real archived candidate source identity):

| Probe | Fixture | Exit | Admission | Comparator status |
|---|---|---:|---|---|
| U01 | P01: checkpoints only, no science transit rows | 0 | PASS | QUALIFIED |
| U02 | P01 + one identical `unplanned-transfer,PASS` row on BOTH sides and a matching `transfer_id` checkpoint column | 0 | PASS | QUALIFIED |

U02 is the essential proof: a symmetric, unplanned corpus is indistinguishable from
a full campaign without an external expected plan. The real 14-case pair is not
claimed incomplete; this is a boundary of the comparator's purpose.

## 2. The wrapper

`tools/research/verify_campaign_scope.py` (SHA-256
`b4e679c25ea273f673d520cca9457103900bd1997f56f068e500c1bccad50aa8`) adds the
external scope check without changing comparator semantics:

- **Immutable plan** (`campaign-scope-plan-v1`, self-hashed `plan_sha256`):
  source pins per side, comparator policy/engine hashes, expected corpus keys,
  mode-to-cardinality map, `units_per_key`, duplicate policy, exact per-side file
  inventory, optional per-case file mapping bound to a case-key template.
- **Corpus derivation from the actual trees**: unique keys from the declared
  corpus file/columns; missing, extra, duplicated (under `reject`), wrong-ID and
  whole-family loss are rejected even when both sides are identical.
- **Per-case seed binding**: with a `case_key_template`, each expected file must
  carry the prefix rendered from its own case key, so a swapped seed association
  cannot hide behind an unchanged global file count.
- **Separate statuses**: `SOURCE_ADMISSION_PASS`, `SCIENCE_EQUIVALENT`,
  `campaign_scope` and `FULL_CAMPAIGN_QUALIFIED`; admission without corpus is
  never promoted.
- **Receipt binding**: `campaign-scope-receipt-v1` records plan hash, policy and
  engine hashes, both actual tree-inventory digests and corpus-key digests.
  `--verify-receipt` recomputes everything and rejects stale, foreign or
  hand-edited receipts.
- **Exit codes**: 0 only for `FULL_CAMPAIGN_QUALIFIED`; 1 for deterministic
  mismatch or incomplete corpus; 2 for invalid plan/tree/policy/receipt input.

## 3. Controls (expected vs actual)

Toy fixtures are tool controls, never science; they run the real comparator engine.
Unit suite `tools/research/tests/test_verify_campaign_scope.py` (SHA-256
`e4bdd25cde46ae1dacc3bc2f823297874a852746898082ee7dc722eb1311eb67`): 15 tests, all OK.

| ID | Input | Required | Actual |
|---|---|---|---|
| SC01 | identity-only, no corpus on both sides | not full-qualified | NOT_QUALIFIED |
| SC02 | both sides equal one unexpected transfer | reject | NOT_QUALIFIED |
| SC03 | full plan, both omit the same case | reject | NOT_QUALIFIED |
| SC04 | same count, wrong case ID | reject | NOT_QUALIFIED |
| SC05 | duplicated execution key / duplicate masking a missing case | reject | NOT_QUALIFIED |
| SC06 | both sides omit the same file family | reject | NOT_QUALIFIED |
| SC07 | full plan declared, gzip mode requested | reject | NOT_QUALIFIED |
| SC08 | stale/foreign receipt, mutated tree | reject | ScopeError (exit 2) |
| SC09 | real full 14-case plan + retained trees | QUALIFIED (carried class) | FULL_CAMPAIGN_QUALIFIED |
| SC10 | real gzip 1-case plan + retained trees | QUALIFIED for gzip | FULL_CAMPAIGN_QUALIFIED |
| SC11 | wrong pin / unbound provenance | reject | P02-P09 unchanged (existing 39 comparator tests OK); toy plan without admission reports NOT_APPLICABLE |
| SC12 | mutation in a deterministic artifact | reject | NOT_QUALIFIED |

The existing comparator suite was not weakened: 39/39 tests pass, and P01-P09 keep
their repaired exits 0,2,2,2,2,1,1,2,2 at the comparator layer; P01 is explicitly
nonqualifying at the full-campaign layer (SC01).

## 4. Real Replay qualification (carried trees, fresh scope admission)

Exact plans: `campaign-plans/replay-full.plan.json` (plan SHA-256
`8ffd07608091e548178c7954c7cef2eb9b3f797e77c0fec5cdd7951864df0ad8`) and
`replay-gzip.plan.json` (`a2af06719b4be10e251378e040d461e61d89b4f3120d918f803787e74bc8240d`).
Case lists are parsed from the pinned Replay source at `c948725` and independently
cross-checked at `c1dba86`.

| Mode | Cases | Reference files | Candidate files | Admission | Result |
|---|---:|---:|---:|---|---|
| full | 14 | 217 | 218 (v2 sidecar) | PASS | FULL_CAMPAIGN_QUALIFIED |
| gzip | 1 | 61 | 62 (v2 sidecar) | PASS | FULL_CAMPAIGN_QUALIFIED |

Both receipts verify with `--verify-receipt` against the actual retained trees.
These are `CARRIED_VERIFIED` trees (generated at `c1dba86`, revalidated at the final
candidate), not fresh generation.

## 5. Limits kept explicit

- The wrapper can only be as correct as the plan. A plan that omits a case would
  legitimize the omission; plans are therefore source-derived, reviewed and
  hash-frozen, and the Replay plan is cross-checked against two source revisions.
- The comparator remains the owner of source admission and scientific equivalence;
  the wrapper does not re-implement it.
- C4 has no completed full plan: the 200-seed baseline-v6 input is missing and the
  measured runtime is many hours per side (see `campaign-execution-and-resources.md`).
