# Phase 3B.4a.5.4.4 closeout final report

Date: 2026-12-21. Continuation of 5.4.4 (not a new 5.4.5). Start revision
`ab7f2878fd8e444af5d5cd47a959b20c7770a330`; implementation commit `378832d`
(branch `phase3b4a544-closeout`); evidence commit follows the final gates. No push
was made for this change.

## 1. Scoped verdict

- **5.4.4 subphase: `PHASE_3B4A544_EXECUTABLE_RESEARCH_CLOSURE_PARTIALLY_ACCEPTED`** -
  F01-F20: **19 PASS, 1 PARTIAL (F12)**. Not COMPLETE while F12 is PARTIAL.
- **H01 (external historical gate): `OWNER_DECISION_PENDING`** - separate from F.
- **Original Phase 5.4 parent: PARTIAL** - 12 PASS / 10 PARTIAL (A02, A04, A05, A06,
  A08, A10, A11, A14, A19, A21); no promotion.
- 5.3 architecture matrix unchanged (12 PASS / 13 PARTIAL / 0 NOT_ENFORCED);
  performance statuses verbatim `BLOCKED_REPEATABILITY`, `NOT_PROVEN`,
  `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`.

## 2. Four required campaigns

| Campaign | Mode | Expected/side | Actual/side | Raw exits ref/cand | Comparator | Scope verdict | Wall / size |
|---|---|---:|---:|---|---|---|---|
| C1 terrainHierarchyPhase3A2 | 250 m, 16 km, lake ON | 5 | 5 | 0/0 | EQUIVALENT (exit 0) | FULL_CAMPAIGN_QUALIFIED | ~120 s; 1.5 MB |
| C2 terrainRegionalPartitionQualification | qualification 20 seeds x 2 sizes | 40 | 40 | 0/0 | EQUIVALENT (exit 0) | FULL_CAMPAIGN_QUALIFIED | background; 52 MB |
| C3 terrainResearch | default `--count=200 --png=true` | 200 | 200 | 0/0 | EQUIVALENT (exit 0) | FULL_CAMPAIGN_QUALIFIED | 141 s ref / 94 s cand; 124-126 MB |
| C4 terrainFlowResearch | `--full` | 4000 units | pilot only | - | not run | BLOCKED | pilot 64.91 s; 2.6 MB |

C4 is blocked on an external historical input: `noise-baseline-compatibility.csv`
needs a v6 baseline row per seed, only seeds 24301/285101 are retained, and
historical v6 values cannot be reconstructed from the current tree. Even if
supplied, the measured pilot projects to roughly 10-14 hours per side. No seed,
resolution or repeat count was reduced. Exact continuation:
`./gradlew :core:terrainFlowResearch -PresearchArgs="--full --out=<task-owned>"`.

C1-C3 use source-derived immutable plans fixed before the qualified candidate
runs; every receipt verifies against the actual trees.

## 3. AUD-544-01: comparator qualification is not campaign completeness

Reproduced on the actual repaired comparator: P01 identity-only and P01 plus one
symmetric unplanned transfer both exit 0 with admission PASS and status QUALIFIED.
The new `tools/research/verify_campaign_scope.py` adds an external immutable plan,
exact corpus/file-family/mode checks, per-case seed binding and receipt binding,
with separate `SOURCE_ADMISSION_PASS` / `SCIENCE_EQUIVALENT` /
`FULL_CAMPAIGN_QUALIFIED` statuses. Controls SC01-SC08, SC11, SC12 are executable
unit controls (15 tests); SC09/SC10 are the real full/gzip Replay pairs. The 39
existing comparator tests and P01-P09 exits are unchanged. Details:
`aud-544-remediation.md`.

## 4. Legacy cross-revision (F10)

The identical tracked harness was executed on the historical reference `51c863a`
and the candidate `ab7f287` (non-empty logs, exits 0, pre/post status receipts).
Both fresh outputs and the decompressed historical payload are 32,003,590 bytes
with SHA-256 `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121`
- byte-identical (`cmp`). A single-token mutation is detected. Legacy and
Conservative remain distinct. Details: `legacy-fresh-cross-revision.md`.

## 5. Replay and D-infinity

- Replay retained trees (`c948725` reference, `c1dba86` candidate) now qualify
  under strict plans: full 14/14 cases (217/218 files), gzip 1/1 (61/62),
  admission PASS, `FULL_CAMPAIGN_QUALIFIED`; both receipts verify. The four raw
  differences and zero normalized differences are unchanged from 5.4.4; the
  lake-61 `INCOMPLETE_MEASUREMENT_SCOPE` and `MISSING_TRANSFER` tests remain in
  the fresh researchTest run.
- D-infinity retained stream independently re-parsed: 37,192,257 bytes /
  435,953 lines, SHA `bcd68fc7…`, 17 cases, OPT=REF=216,754 exactly per case,
  ACC 2,379, ACCDIGEST 17, TOPO 13, BALANCE 17, INVALID 2. Carried, not fresh.

## 6. Static analysis, tests, architecture, pins, root

- Detekt seven scopes: core main/research/aggregate 0, research 0, **rendering 7
  inherited identities**, lwjgl3 0, android 0; aggregate exit 1 only for those.
  Config SHA `2e554be1…` unchanged; no suppression.
- Functional: **470 tests / 72 suites**, 0 failures, 0 errors, 0 skips
  (core 288/46, researchTest 123/12, rendering 29/6, lwjgl3 30/8); Android debug
  and release Kotlin compile exit 0. Tooling: architecture 59, benchmarks 26,
  research 58, all exit 0.
- `architectureCheck` exit 0: **813 classes / 12 packages / 30 edges / 0 SCC**.
- Pins recomputed from fresh XML: global `3f66bda9…` (18 lines), regional
  `0305a74f…` (163 lines), RG01 asserted, RG05 `f2d79e49…` with
  `UNSATISFIED_CONSTRAINTS`, RG07 both canonical crossings. Headless
  `7d4dcedb…` carried (module not in this gate's command set, no Kotlin change).
- Root `check`: exit 1 solely at `:rendering:detekt` ("7 issues"). Reconciled, not
  green; rendering belongs to 5.5.

## 7. Remaining debt and next step

F12 only: C4 full corpus is blocked on the missing 200-seed baseline-v6 input (and
is a multi-hour resource commitment), and H01 needs an owner decision (A archive /
B prospective baseline / C blocked). Everything else executable in 5.4.4 is done.
Next engineering stage is **5.5 Rendering**; handoff in `handoff-to-phase3b4a55.md`.
No fifth research phase is proposed, and performance stays deferred to 3B.4a.6.

## 8. Delivery

The supplement is packaged as
`rpg-architecture-phase3b4a544-closeout-compact.zip` in `~/Desktop/rpg_dev/` with
`manifest.json` and `manifest.sha256` inside the archive, exact closure, a
delivery receipt beside it, and standalone copies of this report and the audit
finding ledger. The archive hash/size/counts are recorded in the delivery receipt,
not guessed inside this report.
