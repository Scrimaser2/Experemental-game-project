# Acceptance matrix A01-A20 - Phase 3B.4a.5.3

Each criterion evaluated independently against executed evidence (raw logs under
`raw/A0`, `raw/checkpoint-*`, `raw/final/`). Result: **20/20 PASS** within declared scope.

| ID | Verdict | Evidence |
|---|---|---|
| A01 | PASS | Baseline reproduced exactly (92 findings multiset-identical, 617 classes, 432 tests, fingerprints); `finding-ledger.csv` accounts for all 92 exactly once; `baseline-revisions.md`. |
| A02 | PASS | Field-level records + inverted rejection; second-field/nested/custom-holder fixture; PROFILES direct regression test; stale/duplicate schema handling. See `audit-52-remediation.md` AUD-52-01. |
| A03 | PASS (scoped) | Code-attributed method sites (18); undeclared class/method fixtures rejected; declared sites are guarded elapsed-time records only; ARCH-015 remains PARTIAL for full-rule purposes (no taint proof claimed). |
| A04 | PASS (scoped) | Class-reference inventory consumed by boundary/test-isolation/platform checks (class-literal/cast/instanceof/array fixtures); source-derived internal inventory with cross-check (open/sealed/interface/nested forms) + compiled external-consumer fixture. Declared limits recorded. |
| A05 | PASS | Standalone clean-worktree ARCH-012: all production variants (incl. Android release) + all test source sets, 945 vs 123 identities, collisions asserted empty; see `clean-standalone-gate-verification.md`. |
| A06 | PASS | Fail-closed schema validation (missing/invalid/empty/unknown-key policies, empty inventories, malformed classes) with 7 CLI unit tests; `'{}'` fictitious policy removed from all call sites. |
| A07 | PASS | Inventory parser moved to `tools/architecture/` with unit tests; fixture counts reconciled from raw logs (52 labels; logical 22); historical artifacts untouched. |
| A08 | PASS | B: 23 findings eliminated (`881e5d6`); global/world fingerprints exact; final Legacy byte-identical (also re-run at final revision). |
| A09 | PASS | C: 8 eliminated (`728d255`); global/regional exact; independent balance/partition tests pass. |
| A10 | PASS | D: 17 eliminated (`783ebf4`); routing characterization + regional differential exact; grouped contracts inventoried. |
| A11 | PASS | E: 20 eliminated (`1982aa0`); RG04/RG05-restricted/RG06/RG07 exact; shared-budget and measured-vs-authoritative semantics preserved. |
| A12 | PASS | F: 19 eliminated (`c50cae5`); hierarchy hash/canonical tests exact; spatial profile-independence retained in changed code only. |
| A13 | PASS | G: 5 eliminated (`3e65efc`); interleaved order, early failures, reuse modes and publication ownership verified by generator/request-order/retained tests + differentials. |
| A14 | PASS | `:core:detektMain` 0 and aggregate 0 main (measured); config byte-identical, no suppressions/baselines/scope moves; other scopes 167/18/7/0/0 with no new identities; migrations ledgered (no external in-tree consumer blocked). |
| A15 | PASS | Full architecture gate set exit 0 at final (logical/spatial/deterministic/internal/test-isolation/headless/renderer/repository/module); 0 SCCs; no forbidden dependency/leakage/nondeterministic regression in scoped evidence. |
| A16 | PASS | 433 functional tests (432 baseline + 1 new PROFILES regression), 67 suites, 0/0/0; Android debug+release PASS; benchmark infra 26 PASS. |
| A17 | PASS | Global 18/18 and regional 163/163 exact hashes; RG05 restricted preserved; characterization/retained suites pass; zero unexplained divergences. |
| A18 | PASS | Final Legacy candidate byte-identical to verified historical reference (32,003,590 bytes); headless pin + controls exact. |
| A19 | PASS | Root `check --continue` executed: failures limited to `:core:detekt` (156), `:research:detekt` (18), `:rendering:detekt` (7); performance statuses preserved; no push, no unauthorized infrastructure. |
| A20 | PASS | Checkpoint ledger, finding ledger, raw XML/logs/inventories, manifests (this directory + compact ZIP, hashes verified) delivered; remaining limitations explicit in `remaining-debt.md`. |
