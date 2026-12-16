# Acceptance matrix A01–A22 (partial session)

| ID | Status | Note |
|---|---|---|
| A01 | PASS | Starting revision verified `1790b30`; baseline 0/167/156/18/7 reproduced; 185-record ledger built from actual XML + Appendix A |
| A02 | PARTIAL | Baseline worktree created; entrypoint inventory from actual Gradle scripts; runner receipts incomplete |
| A03 | PARTIAL | Comparison contract and artifact inventory predeclared; comparator sensitivity controls not implemented |
| A04 | PARTIAL | AUD-53-01 reconciled to 804; 02/03 recorded truthfully as missing historical raw; 04/05 tracked as residual |
| A05 | PASS (Detekt) | 31 flow findings resolved; independence preserved in source; same-input numerical qualification not rerun |
| A06 | PARTIAL | TerrainNoiseResearch clean; TerrainResearch still has 25 findings |
| A07 | PARTIAL | Resolution/topology clean; Phase2F coordinator has 3 residual findings |
| A08 | PARTIAL | Most E files clean; Replay has 20 findings; case execution not rerun |
| A09 | PASS (Detekt) | 7 benchmark findings resolved; timing boundaries preserved in source |
| A10 | PARTIAL | Both G files clean; pixel comparison of atlas/diagnostics outputs not executed |
| A11 | PARTIAL | Not all entrypoints executed in baseline/candidate comparison |
| A12 | PARTIAL | Core research 45 remaining; standalone Research 0 |
| A13 | PASS | Rendering 7 unchanged; no scope transfer |
| A14 | PARTIAL | No production changes; two files still exceed thresholds |
| A15 | NOT_RUN | Architecture gates not executed in this session |
| A16 | PARTIAL | 86/86 research tests pass; full 433-suite and Android compile not verified here |
| A17 | NOT_RUN | Global/regional characterization not re-executed |
| A18 | NOT_RUN | Legacy and headless evidence not re-executed |
| A19 | PARTIAL | Output isolation preserved in source; streaming behavior unchanged |
| A20 | PARTIAL | Root check not rerun; expected sole failure remains Rendering |
| A21 | PARTIAL | Ledger and report delivered; full per-checkpoint raw evidence incomplete |
| A22 | BLOCKED | Canonical archive not assembled |

Parent verdict unchanged. No performance or universal scientific claim is made.
