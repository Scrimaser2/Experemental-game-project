# Current acceptance matrix F01-F20 (closeout)

Date: 2026-12-21. Implementation `378832d` on `phase3b4a544-closeout`, based on
`ab7f2878fd8e444af5d5cd47a959b20c7770a330`. PASS = demonstrated; PARTIAL = some
required evidence missing; BLOCKED = external prerequisite; FAIL = contract violated.

| ID | Required evidence | Status | Evidence / residual |
|---|---|---|---|
| F01 | exact refs, clean protected inventory, owner tree preserved | PASS | `baseline-revisions.md`, `protected-diff-and-lineage.md`; owner worktree untouched |
| F02 | original AUD-543 P01-P09 reproduced | PASS | 5.4.4 raw receipts retained; repaired exits unchanged 0,2,2,2,2,1,1,2,2; U01/U02 reproduced (`raw/probes/aud544-probe-receipts.json`) |
| F03 | strict per-side provenance admission | PASS | real Replay full/gzip admission PASS; no comparator change |
| F04 | typed v2 producer, failure NOT_VERIFIED | PASS | 9 ReplayProvenance controls carried in fresh `:core:researchTest`; no source change |
| F05 | provenance not masking science | PASS | SC11/SC12 scope controls; P08 unbound-provenance reject retained |
| F06 | revision-authenticated directional row adapter | PASS | adapter untouched; gzip reference normalization retained; no broader normalization |
| F07 | preserved tooling identities and policies | PASS | architecture 59, benchmarks 26, research 58 tool tests exit 0 |
| F08 | full/gzip Replay qualification + strict corpus scope | PASS | `replay-scope-revalidation.md`: full 14/14 and gzip 1/1 `FULL_CAMPAIGN_QUALIFIED`, admission PASS; SC01-SC12 controls (`aud-544-remediation.md`) |
| F09 | D-infinity exact durable evidence | PASS | `dinf-carry-recheck.md`: 17 cases, OPT=REF=216,754, SHA `bcd68fc7…`; carried, source unchanged |
| F10 | Legacy exact retained and fresh comparison evidence | PASS | `legacy-fresh-cross-revision.md`: fresh both sides byte-identical (32,003,590 / `aadaa5d1…`) to historical payload; mutation control detects |
| F11 | reconstructed Phase2B characterization, history separate | PASS | 350,017 checks / 0 failures retained; reference exit 1 preserved; H01 external |
| F12 | Flow full/default and authentic/prospective input DAG | PARTIAL | full 4,000-unit corpus not executed: 200-seed baseline-v6 input missing (only 2 seeds retained) and projected ~10-14 h/side; pilot 64.91 s measured; H01 `OWNER_DECISION_PENDING` |
| F13 | Resolution real PNG-on and required Topology/Phase2F modes | PASS | bounded two-side PNG-on carried (57 deterministic artifacts incl. decoded RGBA PNGs equal); stale NOT_RUN metadata corrected here; Topology/Phase2F carried |
| F14 | full RegionalPartition, lake ON, Terrain default and other modes | PASS | fresh two-side `FULL_CAMPAIGN_QUALIFIED`: C1 lake ON 5/5, C2 40/40, C3 default PNG-on 200/200, each comparator EQUIVALENT; other modes carried |
| F15 | typed complete execution matrix | PASS | `research-execution-matrix.csv` 31 rows x 25 fields regenerated from receipts: 26 PASS / 1 PARTIAL / 2 BLOCKED / 2 DEFERRED |
| F16 | seven Detekt scopes, 185 research IDs, protected scope | PASS | `static-analysis-before-after.md`; rendering exactly 7 inherited, all other scopes 0; ledger referenced by hash |
| F17 | tests/Android/architecture/pins | PASS | 470 tests / 72 suites, 0 failures; Android debug+release compile; architecture exit 0 (813/12/30/0); pins matched (`test-suite-inventory.md`, `architecture-and-pins.md`) |
| F18 | root check reconciliation, limitations preserved | PASS | root `check` exit 1 solely `:rendering:detekt` (7 inherited); performance statuses unchanged; not reported green |
| F19 | row-derived original crosswalk and H01 classification | PASS | `original-phase54-acceptance-crosswalk.md` 12 PASS / 10 PARTIAL; no parent promotion |
| F20 | durable evidence and archive verification | PASS | supplement ZIP with manifest records inside, independent verification, delivery receipt beside it |

Row-derived counts: **19 PASS / 1 PARTIAL (F12) / 0 BLOCKED / 0 FAIL**
(H01 is a separate external historical gate, not an F row).
Verdict: `PHASE_3B4A544_EXECUTABLE_RESEARCH_CLOSURE_PARTIALLY_ACCEPTED` -
not COMPLETE while F12 is PARTIAL.
