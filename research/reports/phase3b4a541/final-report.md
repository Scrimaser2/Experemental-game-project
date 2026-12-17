# Phase 3B.4a.5.4.1 final report

**Verdict: `PHASE_3B4A541_TERRAIN_RESEARCH_CLOSURE_PARTIALLY_ACCEPTED`**

Start revision `dbdc6bf52be841a1e3dc799d7c71c8cbfff7ee60` (main, verified by `git status`/`rev-parse`).
Implementation commit `cbd6f32729e27630d5056df62d7056f14a142991` (checkpoint 1 `4c2e5df...` + checkpoint 2).
Independent reference `1790b300858d51d7b436705a968cd926c2b4e78c`; partial implementation
`551c6b73a373e7601d4db76140ba4af946c44fca`. No push was performed.

## Results

- Comparator `tools/research/compare_artifacts.py`: CMP01-CMP16 plus harness-identity controls,
  21 verification tests OK; it consumed real runner artifact trees for every compared family.
- AUD-54-01: anchor state was hoisted to experiment lifetime at `551c6b7`; the reference owns it
  per `(seed, detail mode)`. The retained bad implementation (only the OOM stringification fixed)
  observed one state id for all groups and seed 285101 reusing seed 24301's anchors
  `(77500,172500)-(347500,337500)` instead of its own `(257500,187500)-(332500,102500)`.
  Corrected ownership produces a tree equivalent to the reference (both pairs per seed/mode,
  both detail modes, `--report-from`, `--diagnostics-from`, saved inputs unchanged).
  A second real defect was found in the same revision: `"$ctx.seed"` stringified the whole
  pair context (worlds included) and caused `OutOfMemoryError`; fixed at 4 sites.
- AUD-54-02: harness identity scope v2 over the five protocol-affecting files, implemented
  independently in Kotlin and the shell launcher; wrong external digest rejected, correct one
  accepted as `external-verified`; historical single-file hashes not relabelled.
- AUD-54-04: `TerrainResearch` decomposed (1,443 → 99-line dispatcher plus 8 owned classes and
  4 reused partial helpers). `:core:detektResearch` = **20**, all in the unchanged Replay file;
  TerrainResearch and every helper = 0; no new finding identity.
- Ledger: 185 original records, **165 RESOLVED_STATIC**, **20 OPEN_DEFERRED_REPLAY**.
- Compatibility provenance: the stale `core/src/main` path is confirmed nonexistent; the
  manifest now hashes the actual research source. The runner itself is `BLOCKED_INPUT` (no
  authentic 200-seed Phase 2B archive; no bounded mode).
- Hierarchy Phase 3A regression found by the comparator: the `README.md` output was lost in the
  5.4 extraction; restored (AUD-541-02) and now equivalent.
- Real bounded comparisons: TerrainResearch (3 seeds, PNG on/off, practical effects, report-only),
  Phase 2F, Noise pilot, Resolution 175/350, TopologyAudit, Hierarchy 3A/3A1/3A1b/3A2, Stage C
  replay, RegionalPartition (seed=24301), Flow D8+DINF, FlowPerformance, FlowScaling, runtime
  benchmark, atlas and asset diagnostics - all **EQUIVALENT** under declared policies (only
  source-defined telemetry volatile).
- Benchmark protocol: 2 cases × 2 modes × 1 sample; fingerprints identical across revisions;
  timing/GC/provenance fields retained as volatile raw values.

## Gates

- `:core:test` 288, `:core:researchTest` 102 (86 original + 16 new), `:rendering:test` 29,
  `:lwjgl3:test` 30 - 449 total, 0 failures/errors/skips. Android debug/release compile EXIT=0.
- Global differential 18/18 hash `3f66bda9...` and regional 163/163 hash `0305a74f...` match the
  protected values; RG01-PIN `8c543d98...`, RG05 `f2d79e49...`, RG07 crossings retained.
- Headless pin `7d4dcedb...` PASS, six negative controls + permitted archive control.
- Legacy historical artifact verified by decompression: 32,003,590 bytes, `aadaa5d1...`;
  current Legacy tests 2/2 and retained contract 4/4 PASS; new cross-revision run deferred to .5.4.3.
- `architectureCheck` in a clean worktree: **EXIT=0** (Core main 708 classes unchanged; combined
  813 classes / 12 packages / 30 edges / 0 SCCs; research standalone 17 classes).
- Detekt: coreMain 0, coreResearch 20 (Replay only), core aggregate 19 (overlapping subset),
  standalone research 0, rendering 7 unchanged by identity, lwjgl3 0, android 0; unique debt 27.
- Root `check`: **EXIT=1**, failed tasks only `:core:detekt` and `:rendering:detekt` (inherited deferred scope).
- Analyzer tests 59 OK; benchmark infrastructure tests 26 OK.

## Limitations

- A08/A14 remain BLOCKED/PARTIAL: authentic Phase 2B archive unavailable; no bounded runner mode.
- Full default campaigns, Replay decomposition, renderer qualification and performance campaign
  are not run here (deferred to .5.4.2/.5.4.3/.5/.6).
- Performance statuses preserved verbatim: routing `BLOCKED_REPEATABILITY`, lake/current
  hydrology `NOT_PROVEN`, `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`.
- No claim of numerical equivalence beyond the tested corpus, no performance gain claimed.

Parent `.5.4` and `.5` verdicts remain PARTIALLY_ACCEPTED.
