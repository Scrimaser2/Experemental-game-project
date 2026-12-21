# 5.4.3 acceptance matrix (Q01–Q20)

Status vocabulary: PASS demonstrated, PARTIAL some evidence but requirement not completely
demonstrated, BLOCKED unavoidable missing prerequisite after documented recovery,
FAIL observed contradicts contract.

| ID | Criterion | Status | Evidence | Residual |
|---|---|---|---|---|
| Q01 | Verified revisions, protected source inventory, original 185 lineage, immutable references | PASS | baseline-revisions.md; detekt.yml hash unchanged; ledger 185/185 | none |
| Q02 | Source-grounded remediation of Replay stale paths and versioned real provenance with negative controls | PASS | replay-provenance-contract.md; v2 identity; CMP17/18/21 | producer mutation experiment not rerun after external deletion; property covered by Kotlin control and independent Python recomputation |
| Q03 | Comparator fail-closed side-specific identity/schema validation, all existing tests preserved | PASS | comparator-remediation-and-negative-controls.md; 8 probes reproduced; CMP01–CMP26 | none known in exercised scope |
| Q04 | Fresh clean committed full Replay comparison, gzip/single-case, correct actual side-specific provenance | PASS | replay-clean-revision-characterization.md: full pair EQUIVALENT, gzip pair EQUIVALENT | none |
| Q05 | MISSING_TRANSFER and lazy lake-61 cases directly characterized; honest branch/CLI coverage | PASS | replay-branch-coverage.md | none |
| Q06 | Phase 2B historical archive recovered or source-proven historical regeneration, actual 200-seed provenance verified | PARTIAL | phase2b-archive-recovery.md; 200-seed source-defined regeneration | no authentic historical archive (owner input) |
| Q07 | Actual full Phase 2B reference/candidate compatibility PASS, complete artifact comparison | PARTIAL | phase2b-compatibility-qualification.md: 350017 checks / 0 fails both sides, byte-identical outputs | historical authentication unproved |
| Q08 | Independent pre/post D-infinity exact raw-bit routing and accumulation verification with controls | PASS | dinfinity-independent-raw-bit-qualification.md: 435953-line stream identical 1790b30 vs candidate; 7 mutation + 2 invalid controls | none |
| Q09 | Actual fresh Legacy cross-revision candidate vs historical pin; precise historical execution vs retention evidence | PASS | legacy-flow-cross-revision.md: fresh both sides == retained payload | none |
| Q10 | Required TerrainResearch/Noise/Flow default modes and authentic upstream DAG qualified | PARTIAL | research-entrypoint-inventory.md; carried 5.4.1 receipts, fresh 200-seed noise campaign | flow full default not run; carried evidence |
| Q11 | Resolution PNG-on, Topology and Phase2F required modes, ownership and output reconstruction qualified | PARTIAL | carried receipts; Topology and Phase2F qualified; Resolution PNG-off only | Resolution PNG-on inherited missing input |
| Q12 | Hierarchy/StageC/full RegionalPartition required modes verified | PARTIAL | carried receipts; RegionalPartition seed=24301 mode only | full partition corpus not run |
| Q13 | Research benchmark protocol/harness identity and real standalone atlas/diagnostics equivalent | PASS | benchmark-and-asset-contracts.md; harness identity v2 unchanged; carried asset receipts | renderer microbenchmark deferred |
| Q14 | Complete research execution matrix, explicit bounded/full/optional/deferred and no hidden applicable failures | PARTIAL | research-execution-matrix.csv | carried/bounded rows and deferred performance rows are explicit |
| Q15 | 185 resolved identities, seven-scope results, zero new findings; production/asset/config protected diff empty | PASS | static-analysis-before-after.md; finding-ledger.csv; protected diff empty | none |
| Q16 | 457+ retained functional tests and all tooling tests PASS; Android debug/release compile | PASS | complete-test-suite-inventory.md: 461/71, tools 59/26/31, Android compile OK | none |
| Q17 | Architecture gate, negative controls and global/regional/headless pins; source-set isolation retained | PASS | architecture-verification.md; global/regional/headless reports | none |
| Q18 | Actual root check reconciled; only inherited rendering failure; performance/parent limitations truthful | PASS | root check exit 1 only at `:rendering:detekt` (7 inherited); inherited-limitations.md | not a green root build |
| Q19 | Original 5.4 A01–A22 and 5.4.1/5.4.2 evidence crosswalk; justified closure or exact residual | PARTIAL | original-phase54-acceptance-crosswalk.md | A08/A14 historical authentication; other carried A rows |
| Q20 | Verified final compact archive, durable reproduction ledger and complete delivery | PASS | manifest.json, ZIP and external delivery receipt (Section 15) | none |

Totals: 11 PASS, 9 PARTIAL, 0 BLOCKED, 0 FAIL. Q06/Q07 are PARTIAL because the authentic
historical Phase 2B archive is absent; the executed regeneration and compatibility work
is reported separately and is not presented as historical authentication.
