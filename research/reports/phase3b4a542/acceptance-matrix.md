# Acceptance matrix - Phase 3B.4a.5.4.2 (A01-A20)

These A01-A20 belong only to 5.4.2. They do not replace 5.4.1 A08/A14 or the original
5.4 A01-A22, whose verdicts remain unchanged (`parent-acceptance-status.md`).

| ID | Mandatory acceptance | Status | Evidence |
|---|---|---|---|
| A01 | Verified phase start, independent reference, source/Detekt baseline, protected inventory | PASS | `baseline-revisions.md`, `scope-and-protected-source-inventory.md`, `raw/detekt/baseline-research-console.log` (20 original findings reproduced) |
| A02 | Exact CR-050..CR-069 identities and unchanged historical ledger lineage | PASS | `finding-ledger.csv`: 185 unique IDs; only CR-050..069 status fields changed |
| A03 | Complete block responsibility and ownership inventory | PASS | `replay-responsibility-map.md`, `replay-state-ownership.md` |
| A04 | Cohesive decomposition with thin compatible entrypoint and no architectural evasion | PASS | 48-line entrypoint; `source-metrics.md`; no suppression/baseline/threshold change |
| A05 | CLI, validation, inputs and caller contract preserved | PASS | `replay-entrypoint-contract.md`; options unit tests; full and gzip executions |
| A06 | Case/run state lifetime, deterministic ordering, numerical semantics preserved | PASS | `replay-state-ownership.md`; full-corpus receipt EQUIVALENT (`raw/comparisons/cmp-replay-full.json`) |
| A07 | Lake scope, independent measurement and shoreline stitching equivalent on relevant corpus | PASS | `ReplayLakeMeasurement`, `ReplayShorelineStitcher`; lake-bearing cases in 217-file full corpus EQUIVALENT; diverging lake-61 case verified single-case EQUIVALENT after lazy-measurement fix |
| A08 | Result/component/contract hashes proven equivalent including ordered input semantics | PASS | `replay-hash-contract.md`; checkpoint `input_fingerprint` and component fingerprint files byte-identical in full receipt; existing mutation tests pass |
| A09 | Full artifact schema and publication preserved, all applicable families | PASS | `replay-artifact-schema.md`; 217/217 files compared, no missing/extra; PNG decoded equal; gzip mode EQUIVALENT |
| A10 | Actual original-vs-new 3A2b Replay executed, predeclared supported scenario matrix equivalent | PASS | `replay-execution-matrix.csv` (22 scenarios); full corpus + single-case + gzip receipts EQUIVALENT exit 0 |
| A11 | Comparator controls and real Replay negative mutation controls PASS | PASS | `comparator-negative-controls.md`; 21 tool tests OK; 10/10 real-artifact controls |
| A12 | Core research 0, core main 0, core aggregate 0, standalone research 0 | PASS | `static-analysis-before-after.md`, `raw/detekt/*.xml` |
| A13 | Ledger 185 RESOLVED_STATIC, 0 deferred, no new finding identity, actual source improvement | PASS | `finding-ledger.csv`; `source-metrics.md`; research Detekt zero |
| A14 | Rendering seven exact inherited identities; lwjgl3/android zero; no gate/config/suppression changes | PASS | `static-analysis-before-after.md` (identity-level reconciliation) |
| A15 | Protected production source and assets unchanged; source-set isolation | PASS | `scope-and-protected-source-inventory.md`; protected diff empty c948725..ecc5450 |
| A16 | All functional and tooling tests pass; Android debug/release compile; tests retained | PASS | `complete-test-suite-inventory.md` (457 functional, 0 failures); `raw/junit/`; clean root log (Android compiles pass) |
| A17 | Existing architectureCheck and negative fixtures pass in clean worktree; graph contracts retained | PASS | `architecture-verification.md`: clean `architectureCheck` EXIT 0; combined 813 classes / 12 packages / 30 edges / 0 SCCs |
| A18 | Global/regional/headless pins, current Legacy tests and historical payload verification, prior regressions preserved | PASS | `production-regression-verification.md`: 18/18 and 163/163 pins, RG01-PIN/RG05, headless pin `7d4dcedb...` with all controls, Legacy 2/2 + 4/4, historical payload re-verified by decompression |
| A19 | Root check honestly characterized; inherited statuses/limitations retained; no parent promotion | PASS | `raw/logs/root-check-clean.log`: EXIT 1, only `:rendering:detekt` failed; `parent-acceptance-status.md`; `inherited-limitations.md` |
| A20 | Truthful reproducible evidence, verified archive closure and complete handoff | PASS | `reproduction.md`, `manifest.json` (130 payload files, 652,362 bytes), compact archive at owner delivery location with `.sha256` sidecar; closure independently verified (CRC, manifest SHA-256, byte-identical standalone final report and ledger) |

Scoped verdict is recorded in `final-report.md` only after every row has executed evidence.
