# Phase 3B.4a.5.4.4 final report

Date: 2026-12-21. Implementation commit `9af723178cf5879ff206e86d99399fd03520679e`
(branch `phase3b4a544-impl`, task worktree `~/.codex/worktrees/phase3b4a544/impl`).
No push was made; the owner's `main` worktree was never reset or cleaned.

## 1. Scope and verdicts

- **5.4.4 subphase: `PHASE_3B4A544_EXECUTABLE_RESEARCH_CLOSURE_PARTIALLY_ACCEPTED`.**
  F01–F20: 18 PASS, F12 and F14 PARTIAL. Exact counts are in
  `current-acceptance-matrix.md`; a PARTIAL is never counted as PASS.
- **Original Phase 5.4 parent: PARTIAL.** The authentic 200-seed Phase 2B archive is
  still absent. No parent promotion is made.
- **H01 historical gate: `OWNER_DECISION_PENDING`** (separate from F).
- 5.3 architecture matrix unchanged (12 PASS / 13 PARTIAL / 0 NOT_ENFORCED);
  performance statuses verbatim `BLOCKED_REPEATABILITY`, `NOT_PROVEN`,
  `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`.

## 2. Revisions and scope

Start `8915914` (5.4.3 final evidence), implementation `9af7231`. Five tracked files
changed: `tools/research/compare_artifacts.py`, the Replay policy,
`tools/research/tests/test_compare_artifacts.py`,
`core/src/research/.../ReplayProvenance.kt` and the new
`ReplayProvenanceCaptureTest.kt`. Evidence is added under
`research/reports/phase3b4a544/`. No production gameplay/hydrology/rendering file
changed; protected diff empty. Details: `baseline-revisions.md`.

## 3. Audit findings

| ID | Old behavior | New behavior | Direct evidence |
|---|---|---|---|
| AUD-543-01 | admission only on common files; optional pins; scope/status unvalidated; unbound provenance columns skipped science | per-side admission, mandatory pins, strict v2, bound provenance columns | P01–P09: original exits 0,0,0,0,2,0,0,0,0 → repaired 0,2,2,2,2,1,1,2,2 (`raw/probes/probe-receipts.json`) |
| AUD-543-02 | any short row on any row kind padded on both sides | directional, revision-authenticated LAKE_SOURCE_PARENT adapter, width exactly 22→23 | `legacy-row-adapter-contract.md`; gzip reference 858 rows normalized, candidate 0 |
| AUD-543-03 | failed Git commands folded into empty output, could claim CLEAN_VERIFIED | typed results; any failed/malformed command = NOT_VERIFIED | `ReplayProvenanceCaptureTest` 9 controls |
| AUD-543-04 | Q prose 11/9 vs rows 13/7; stale A crosswalk | row-derived Q 13/7 and regenerated A crosswalk | `raw/historical-acceptance-recompute.json` |

## 4. Replay revalidation

Retained 5.4.3 trees, exact side pins (`c948725` reference, `c1dba86` candidate):

- gzip pair (1 case, `24301:27905:28079`): admission PASS, `QUALIFIED`, zero
  normalized differences; four raw byte differences (two timing files, checkpoint
  provenance, regional-routing-context migration) - all four explicitly typed, not
  only timing. Science common 61 files, candidate sidecar validated (4,128 files).
- full pair (14 cases, lake-61 `24301:26505:26679`): see `replay-clean-revalidation.md`
  and `raw/comparisons/replay-full.json`. The full comparison is a long-running
  actual comparison; its status is recorded in the acceptance matrix rather than
  assumed. The lake-61 `INCOMPLETE_MEASUREMENT_SCOPE` and `MISSING_TRANSFER` branch
  tests pass in the fresh researchTest run.

## 5. D-infinity and Legacy

- D∞: retained 435,953-line stream SHA `bcd68fc7…` independently parsed: 17 cases,
  216,754 OPT and 216,754 REF records, exact per-case equality, ACC 2,379,
  ACCDIGEST 17, TOPO 13, BALANCE 17, INVALID 2. Harness SHA `02835064…`. Seven
  mutation controls rerun and identical. Carried, not freshly executed.
- Legacy: retained xz decompresses to 32,003,590 bytes / `aadaa5d1…`; three cases in
  order 24301/285101/229668 match the report's world and graph digests and node/edge
  counts. Harness SHA `c2f68f51…`. The 5.4.3 fresh logs were empty, so no fresh run is
  claimed; Legacy and Conservative remain distinct.

## 6. Phase 2B

Current characterization: reconstructed 200-seed inputs at `1790b30`
(`evaluation-seeds.csv` SHA `901e8672…`, exact source order), compatibility outputs
byte-identical between reference and candidate
(`phase-2b-e-d8-compatibility.csv` `894f2dac…`, `input-hashes.csv` `556b9841…`),
350,017 checks, 0 failures, categories 124,662 basins / 62,331 depressions / 161,224
lakes / 1,400 hydrology-validation / 400 river-network. The reference process exits 1
after writing the identical scientific rows because of a stale implementation-hash
path; this is preserved and not counted as a process PASS. Historical authentication
is BLOCKED (H01); the owner is asked once to provide the archive or approve a
prospective baseline.

## 7. Remaining required research modes

Actually executed in this session beyond the audit work: two-side bounded Resolution
PNG-on (1 seed × 175/350/700 × 2 detail modes; 6/6 each side; all 57 deterministic
artifacts including decoded RGBA PNGs EQUAL; only timing-derived charts/report text
differ, raw retained). Phase 2B compatibility was characterized from actual outputs.

Not executed full in this session (resource budget), recorded as PARTIAL with exact
commands in `research-entrypoint-inventory.md` and the matrix: Flow full 200-seed
corpus, RegionalPartition 20-seed qualification, Phase3A2 lake-region ON,
TerrainResearch 200-seed default. Carried with source-identity proof: TopologyAudit,
Phase2F, Hierarchy 3A/3A1/3A1b/3A2(lake off), StageCReplay, FlowPerformance/Scaling,
RuntimeBenchmark, atlas/diagnostics. Deferred by owner: spatialStreamingBenchmark,
terrainRendererMicrobenchmark (3B.4a.6 / 5.5).

## 8. Fresh gates

- Detekt (seven scopes, `--rerun-tasks --continue`): core main/research/aggregate 0,
  research 0, lwjgl3 0, android 0, **rendering exactly the 7 inherited identities**;
  aggregate exit 1 only for those. No suppression added.
- Functional: 470 tests (461 baseline retained + 9 new) across 72 suites, 0 failures,
  0 errors, 0 skips; Android debug and release Kotlin compile exit 0.
- `architectureCheck` exit 0: 813 classes / 12 packages / 30 edges / 0 SCC; ARCH
  negative controls detected.
- Tooling self-tests: architecture, benchmarks, research all exit 0.
- Root `check` exit 1 solely at `:rendering:detekt` (7 inherited findings) - reconciled,
  not a green build.
- Pins recomputed from fresh XML: global `3f66bda9…`, regional `0305a74f…` (126+18+18+1),
  RG05 `f2d79e49…` `UNSATISFIED_CONSTRAINTS`, RG07 both canonical crossings,
  headless `7d4dcedb…`.

## 9. Delivery

The compact evidence archive is built from `manifest.json` (payload counts exclude
`manifest.json`/`manifest.sha256`), and both manifest records are placed INSIDE the
ZIP. Independent verification checks CRC, unique normalized paths, no traversal,
exact manifest closure, every size/SHA-256, manifest hash, ZIP hash/compressed size,
payload count/bytes and byte-identical standalone `final-report.md` and
`finding-ledger.csv`. Exact archive path, bytes, SHA-256, counts and the commit
identities are recorded in the delivery receipt beside the archive in
`~/Desktop/rpg_dev/`; `external-inventory.json` records the retained external
evidence trees.

## 10. Precise residual and next action

1. **H01 (owner):** supply the authentic 200-seed Phase 2B archive (option A), or
   approve a prospective baseline in writing (option B), or leave the historical
   criterion BLOCKED (option C). This is the only gate for original parent A05/A08/
   A14 historical closure.
2. **Research owner (resource budget):** run the four full campaigns listed in
   Section 7; exact commands are in the matrix. Until then their F rows are PARTIAL.
3. **Recommendation:** once the F rows are closed and H01 is isolated, advance to
   **5.5 Rendering** (seven Renderer static/functional qualifications), then 5.6.
   No fifth research continuation should be invented; performance stays deferred to
   3B.4a.6.
