# AUD-542 remediation ledger

Severity is an independent assessment; no production hydrology defect is implied.

| Finding | Original source/blob | Reproduced behavior | Fix commit | Controls | Post-fix result | Residual |
|---|---|---|---|---|---|---|
| AUD-542-01 Replay source revision and dirty fingerprint | `ReplayProvenance.kt` @ `7c327f9` (4 fixed `core/src/main` paths; 3 nonexistent; no collaborator covered) | legacy digest unchanged by a Replay collaborator mutation; full receipt used cherry-pick `-n ecc5450` on `c948725` so recorded revision matched the reference | `33f4f222` | Kotlin legacy/manifest controls; Python independent recomputation; CMP17/CMP18/CMP21 | v2 identity (commit, tree, clean/dirty, tracked-manifest SHA-256) emitted as sidecar; legacy fields preserved and marked legacy; comparator admits per side against CLI-pinned expected identities | Mutation experiment of the real producer not rerun after external work-dir deletion; producer property is covered by the retained Kotlin control and independent Python recomputation |
| AUD-542-02 Comparator provenance policy and fail-closed behavior | `tools/research/compare_artifacts.py` @ `ecc5450` blob `fdc6044…`; policy blob `f12acef…` | all eight audit probes reproduced with exact original exits (C-AUD-02..07 falsely accepted) | `33f4f222` | CMP01–CMP16 retained; CMP17–CMP26 added; all five policies validate | eight probes now rejected with explicit reasons; positive distinct-provenance control accepted; stale receipt removed after failure | None known in the exercised scope |
| AUD-542-03 Replay MISSING_TRANSFER and lazy spillway coverage | `ReplaySeedRun`/`ReplayTransferRun` @ `ecc5450` | branch is not in the 14-case corpus (R20 N/A); lake-61 lazy measurement order was the earlier first mismatch | `33f4f222` (no production change for the branch) | Kotlin direct-branch test with a real `RegionalPartitionResult` lacking the transfer; two consecutive missing cases; lake-61 fresh clean-revision run | exact rows `MISSING_TRANSFER`/`UNSUPPORTED`, gate `transfer_presence`/`UNSUPPORTED`, no generation/measurement side effects, continuation verified; lake-61 pair equivalent with `INCOMPLETE_MEASUREMENT_SCOPE` retained | Full Replay evidence listed in the clean-revision report |
| AUD-542-04 Evidence consistency and provenance | 5.4.2 final report, acceptance matrix, manifest, archives | prose figures inconsistent with measured data; weak execution logs | none (errata only) | independent recomputation | see errata below | Prior reports remain historical |

## AUD-542-04 errata (prior reports unchanged)

| Claim | Historical report | Recomputed | Verdict |
|---|---|---|---|
| Replay decomposition LOC | `final-report.md`: 4,116 physical lines | 4,114 (`git show ecc5450`, 26 files; `source-metrics.md` said 4,114) | final-report figure wrong by 2; source-metrics correct |
| Compact archive payload | `acceptance-matrix.md` A20: 652,362 bytes | `manifest.json`: 130 payload entries summing to 652,526 bytes | A20 figure wrong; manifest internally consistent |

Confirmed weak execution logs in the 5.4.2 archive:
`raw/logs/candidate-full-fix-console.log` contains only `CAND_FULL_EXIT=0`;
`replay-baseline-full.log` and `gzip-canddirty-console.log` are empty. Those receipts
support artifact equality but are limited execution provenance; this phase records full
commands, worktree state, source identity, stdout/stderr and exits separately.
