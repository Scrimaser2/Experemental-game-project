# Phase 3B.4a.5.4.3 final report

## Verdict

**Scoped verdict: PHASE_3B4A543_RESEARCH_FINAL_QUALIFICATION_PARTIALLY_ACCEPTED.**

Q01–Q20: 11 PASS, 9 PARTIAL, 0 BLOCKED, 0 FAIL. The subphase cannot be COMPLETE
because the authentic historical Phase 2B archive is absent (Q06/Q07) and several
original research modes still carry bounded rather than full receipts (Q10–Q12, Q14).

**Original Phase 3B.4a.5.4 stays PARTIALLY_ACCEPTED.** No parent scope was reopened or
closed. Parent 5 architecture and Phase 3B.4a.5 remain PARTIALLY_ACCEPTED; rendering is
deferred to 5.5, root architecture to 5.6, performance to 3B.4a.6.

## Revisions and push status

Start `7c327f907754101dd007781efc8e12ecadc347ee` (owner main, untouched).
Implementation `33f4f222c2a114f59795f0e6a364f3a48ce3b4bc` and
`c1dba860f053918bcc9868ce5473b16d41ec2417` on local branch `phase3b4a543-impl`.
Evidence commit: see `git log` in the delivered repository; nothing was pushed
(no authorization).

## Audit remediation (AUD-542-01…04)

- **01**: ReplayProvenance replaced by a v2 identity: commit, Git tree, clean/dirty
  classification, complete tracked-file manifest (path/size/SHA-256) with canonical
  digest, emitted as `replay-source-identity.json`; legacy checkpoint fields preserved
  and marked legacy. The old algorithm covered only four fixed `core/src/main` paths
  (three nonexistent) and ignored every Replay collaborator. Independent Python
  verifier reproduces the Kotlin digest.
- **02**: all eight audit probes reproduced exactly against the original comparator
  (C-AUD-02…07 were falsely accepted); the repaired comparator validates schema and
  types on both sides before equality, treats revision as typed admission metadata,
  fixes row-filter semantics, rejects unknown/duplicate policy keys, requires
  side-specific expected identities, and deletes stale receipts. 31 tooling tests pass.
- **03**: the MISSING_TRANSFER branch is directly characterized with a real domain
  fixture (exact rows, no scientific side effects, continuation) and lake-61 keeps
  `INCOMPLETE_MEASUREMENT_SCOPE` on both clean sides.
- **04**: errata - 4,116 LOC → 4,114 (measured) and 652,362 → 652,526 payload bytes
  (manifest); prior reports unchanged.

## Phase 2B

Authentic archive: **not found** after a targeted owner-authorized search (owner tree,
build dirs, worktrees, Git history, 5.4.1 evidence). A 200-seed A–F campaign was
regenerated from source-defined defaults and classified
**RECONSTRUCTED_FOR_CHARACTERIZATION** - not historical authentication. Compatibility:
350,017 checks, 0 failures, byte-identical outputs on 1790b30 and the candidate; the
reference process retains its original stale-manifest-path failure (exit 1) and is not
reported as a pass. Owner input needed: the original `noise-phase-2b` archive.

## D-infinity and Legacy

- D-infinity: the same raw-bit observation harness on independent pre-5.4 `1790b30` and
  the final candidate produced byte-identical 435,953-line streams across 17 cases
  (analytic facets/octants, flats, coast, random 16/32/350, real seeds 24301/285101/229668
  at 175), with optimized-vs-reference raw-field equality within each revision, seven
  mutation controls and two invalid-contract controls. No epsilon.
- Legacy: fresh `51c863a` and fresh candidate outputs are both byte-identical to the
  retained 32,003,590-byte historical payload (`aadaa5d1…`).

## Replay

Clean committed revisions only. Full 14-case corpus: reference 217 files, candidate 218
(217 science + v2 sidecar), comparator **EQUIVALENT** with zero differences, both
provenance admissions PASS; gzip single-case pair EQUIVALENT. The intentionally added
sidecar is declared optional and independently validated. The fresh reference also
reproduces the historical 5.4.2 baseline tree (EQUIVALENT), while the historical
candidate pair revalidated with the repaired comparator still shows exactly the three
documented lake-61 divergences, confirming the earlier correction was necessary.

## Research coverage

`research-execution-matrix.csv`: Replay and Phase 2B fresh; every other entrypoint has
unchanged source and dependencies since its 5.4.1 receipt and is carried explicitly;
`spatialStreamingBenchmark` and `terrainRendererMicrobenchmark` are deferred to
performance/renderer phases. No bounded run is relabelled full.

## Gates

- Detekt: core main/research/aggregate, research, lwjgl3, android 0; rendering exactly
  the seven inherited findings (`MenuScreen` ×1, `TileResolver` ×6). Ledger 185/185
  RESOLVED_STATIC.
- Tests: core 288/46 + research 114/11 + rendering 29/6 + lwjgl3 30/8 = **461 tests /
  71 suites, 0 failures/errors/skips**; tooling 59 architecture, 26 benchmark, 31
  research. Android debug/release Kotlin compiles succeeded.
- Architecture: exit 0; Core 708, combined 813 / 12 packages / 30 edges / 0 SCC,
  research 17.
- Pins: global 18 lines `3f66bda9…`, regional 163 lines `0305a74f…`, RG05
  `f2d79e49…` UNSATISFIED_CONSTRAINTS, RG07 crossings retained, headless
  `7d4dcedb…`.
- Root `check`: exit 1, **only** `:rendering:detekt` (7 inherited). This is not a green
  root build.

## Delivery

Compact archive `rpg-architecture-phase3b4a543-compact.zip` with `.zip.sha256` and an
external delivery receipt (ZIP SHA-256, compressed bytes, payload count/bytes) at
`~/Desktop/rpg_dev/`. Standalone `final-report.md` and `finding-ledger.csv` are
byte-identical to the archive entries.

## Next phase

Proceed to 5.5 (rendering) once the owner decides on the remaining research debt;
5.6 and performance 3B.4a.6 stay deferred.
