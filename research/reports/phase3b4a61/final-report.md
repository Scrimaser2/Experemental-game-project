# Phase 3B.4a.6.1 - final report

Performance measurement audit and local baseline. Branch
`phase3b4a61-performance-baseline`, start revision
`00271df00ace3074c6c4ee8021ebed44d3897aeb` (tree
`a6f08b4ad40d72330cbc3f27e53b9f330e56981f`), no production change.
Plan `phase3b4a61-L-local-baseline-v1`, SHA-256
`74406a0c34844a556a3d28fee4fa838a04b634ecb5297c545a7347b623da4bf8`, frozen
before the measurement series.

## RG03 / RG04 / RG05 results (both modes)

Three forks x 10 samples per pair. Wall and thread-CPU are medians of the three
process medians. None of these timings is an admitted baseline - the
repeatability gate failed.

| Case | Mode | wall ms | thread CPU ms | allocated bytes | Status |
|---|---|---:|---:|---:|---|
| RG03 adaptive-routing | uncached | 162.162 | 115.251 | 601018480 | PASS |
| RG03 adaptive-routing | shared-contracts | 136.577 | 104.103 | 588084600 | PASS |
| RG04 lake-bearing-scoped-balance | uncached | 266.259 | 141.495 | 607085824 | PASS |
| RG04 lake-bearing-scoped-balance | shared-contracts | 172.543 | 122.271 | 577305859 | PASS |
| RG05 known-unsatisfied | uncached | 321.112 | 227.318 | 583477128 | UNSATISFIED_CONSTRAINTS |
| RG05 known-unsatisfied | shared-contracts | 318.743 | 192.995 | 514403355 | UNSATISFIED_CONSTRAINTS |

There are no missing numbers for the six P0 pairs. P1 scenarios were not run
(`qualified-lake-free` / standard world and `spatialStreamingBenchmark`), because
the host already failed the timing gate for P0; they are listed as NOT_RUN.

Numerical result: all six aggregate fingerprints
(`RG03 4ca5167d…`, `RG04 164b3639…`, `RG05 f2d79e49…`) are identical across
the three forks and equal to the historical C evidence. RG05 keeps
`UNSATISFIED_CONSTRAINTS` in all 30 samples per mode.

## Four decisions

1. `PHASE_3B4A61_PERFORMANCE_BASELINE_PARTIALLY_ACCEPTED`
2. `LOCAL_BASELINE = BLOCKED_REPEATABILITY` - 6 of 6 pairs present, 6 of 18
   gate combinations pass (all allocation metrics; all wall/CPU fail)
3. `HISTORICAL_ROUTING = PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY`
   preserved; no historical pilot was run in 6.1 (no compatible authorized host)
4. `NEXT_STEP = 6.2 first diagnoses the spread during an idle window; then
   profile in measured-cost order known-unsatisfied > lake-bearing >
   adaptive-routing`

## 1. Can the collector, analyzer and saved data be trusted?

Yes for numerical output and allocation, no for timing on this host:

- The collector is the unchanged project harness (v2 digest
  `bcd330f2…`); every fork produced a complete FULL export
  (60/60 persisted, zero truncation) and the validator independently re-read
  every primary row.
- The analyzer's formula was recovered from source
  (`relative_spread = max/min - 1 <= 0.05` over per-process medians) and an
  independent implementation reproduces all 18 decisions.
- All 25 control probes N01-N12 behave as required, including duplicate-key,
  missing-fork, warm-up-injection, harness/revision/flag/plan mutation,
  SUMMARY/truncation, numerical-pin and RG05-status mutations.
- Saved timing data are not trustworthy as a baseline on this host: the
  observed environment was heavily loaded; allocation and fingerprints are
  stable while wall/CPU spreads are 10-147%.
- Data-quality note: the harness writes the fingerprint unquoted, so a strict
  CSV reader sees extra fields. The project parser truncates the fingerprint at
  the first comma; the aggregate `sha256=` prefix is still correct and was
  verified independently.

## 2. Which scenario x mode pairs have a repeatable baseline?

None. Six pairs were measured in both modes with three forks each; all six
allocation metrics are repeatable, but a "pair baseline" requires wall, CPU and
allocation together. There is no repeatable pair, so the corpus is not a full
baseline.

## 3. Is a historical A/B/C campaign admissible?

No. The historical C-only repeatability gate failed twice (rounds 1 and 2), the
comparison was correctly blocked, and no compatible authorized Linux host,
release or approvals are available in this session. No ratio or speed-up is
claimed.

## Five 5.6 audit findings

| ID | Disposition | Evidence |
|---|---|---|
| AUD-56-01 GL reference provenance | ADDRESSED - identities separated; producer commit inferred as `b7e2120` + dirty patch; receipt's `a6c99d6` is an evidence commit; exact producer identity UNKNOWN; errata recorded | `gl-reference-provenance.md` |
| AUD-56-02 task graph vs execution | ADDRESSED for 6.1 - per-task outcome ledger from the `--info` log, graph kept separate, dry-run cross-check | `audit-56-02-task-graph.md`, `raw/task-attribution/` |
| AUD-56-03 parent criterion 6 | MET recommendation - seven Detekt scopes, 272 Kotlin files analyzed, 0 findings, unchanged config, no baseline or suppressions; parent verdict not promoted | `audit-56-03-parent-criterion-6.md` |
| AUD-56-04 GL handoff | ADDRESSED - full-mode check already executed; PNGs external and hash-verified; personal re-check reproduced all four PASS claims | `audit-56-04-gl-handoff.md` |
| AUD-56-05 raw data | ADDRESSED - compact and raw deliveries with per-payload manifests and independent verification | `manifest.json`, delivery receipt |

## Tests, revisions, push

- Python tooling: benchmarks 26, architecture 59, research 63, rendering 27
  tests, all OK.
- JUnit fresh XML: 480 tests / 76 suites / 0 failures. Identity comparison to
  the 5.6 480-identity set: missing 0, added 0, failed/skipped 0, `ok: true`.
- Android debug/release Kotlin compile: exit 0.
- Root `./gradlew check --rerun-tasks --no-build-cache --continue --no-daemon
  --console plain --info`: exit 0, BUILD SUCCESSFUL, 97 executed tasks. The
  160-task ledger has 106 EXECUTED, 18 UP-TO-DATE, 30 NO-SOURCE, 6 SKIPPED,
  0 FAILED/NOT_OBSERVED.
- `./gradlew architectureCheck ...`: exit 0.
- Seven Detekt scopes: exit 0, 0 findings across 272 Kotlin files; unchanged
  configuration and no baseline/suppressions.
- No production test was removed or weakened; no new production JUnit tests
  were added.

No push, merge or VPS connection was performed. The worktree is a local branch
with measurement/report/tooling changes only. The initial full-check attempt
failed only because the worktree lacked the ignored Android SDK
`local.properties`; after adding it, the full check passed. No tracked source
changed.

## Delivery

The compact and raw archives, per-archive manifests, standalone directory,
delivery receipt and SHA-256 sidecars are generated under
`/Users/redcollar/Desktop/rpg_dev/` and verified by re-reading CRC, record sets,
sizes and payload SHA-256. The final hashes and standalone hashes are in
`rpg-performance-phase3b4a61.delivery-receipt.json`.

## Next step

6.2 should first diagnose the spread during an idle window with the identical
plan, then profile in measured-cost order. Correctness claims for RG03/RG04/RG05
are allowed; timing/throughput/regression claims are not until repeatability
passes. See `handoff-to-phase3b4a62.md`.

## Acceptance

See `acceptance-matrix.json` / `.md` for B01-B20, N01-N12 and the NOT_RUN
registry. Historical and parent statuses are not promoted by this matrix.
