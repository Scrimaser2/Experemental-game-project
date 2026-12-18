# Phase 3B.4a.5.4.2 final report

**Verdict: `PHASE_3B4A542_REGIONAL_REPLAY_DECOMPOSITION_COMPLETE`**

Start revision `c948725a517ba3476d31c5811de8da7b3aa8bfa8` (main).
Implementation commit `ecc5450edcc535036b8da28114f05ba15a59538d`.
Independent reference `1790b300858d51d7b436705a968cd926c2b4e78c`; partial 5.4
`551c6b73a373e7601d4db76140ba4af946c44fca` was not used as a golden reference.
No push was performed.

## Results

- The remaining 20 research Detekt findings in `TerrainHierarchyPhase3A2bReplay.kt` are
  eliminated by behavior-preserving decomposition into 25 research-only collaborators plus a
  48-line entrypoint (4,116 physical lines total; no LOC reduction claimed). No suppression,
  baseline, exclusion, threshold change or source-set move was used.
- Seven-scope Detekt: core main **0**, core research **0**, core aggregate **0**, standalone
  research **0**, lwjgl3 **0**, android **0**; rendering retains exactly the 7 inherited
  identities (MenuScreen 1, TileResolver 6). Unique debt 27 -> 7.
- Ledger: 185 original records, **185 RESOLVED_STATIC**, 0 OPEN_DEFERRED_REPLAY, no new
  finding identity (`finding-ledger.csv`).
- Real Replay differential: single-case checkpoints, diverging case `24301:26505:26679`
  (lazy lake measurement fix) and gzip mode are EQUIVALENT. The full 14-case corpus
  (217 files per side) compares **EQUIVALENT, exit 0**, with no differences; only the two
  declared timing files differ byte-wise. Receipt: `raw/comparisons/cmp-replay-full.json`.
- Comparator: existing 21 tool tests OK; 10/10 real-artifact negative controls behave as
  expected (identical/volatile accepted; deterministic, missing/extra, reordered, PNG-pixel
  and policy mutations rejected; empty tree exit 2).

## Gates

- Functional tests (clean worktree, fresh JUnit XML in `raw/junit/`): `:core:test` 288/46,
  `:core:researchTest` 110/11, `:rendering:test` 29/6, `:lwjgl3:test` 30/8 — **457 total,
  0 failures/errors/skips**. Android debug/release compile pass. Tooling self-tests separate:
  analyzer 59 OK, benchmark 26 OK, comparator/verification 21 OK.
- `architectureCheck` in a clean worktree of the implementation commit: **EXIT=0**
  (Core main 708 classes; combined 813 classes / 12 packages / 30 edges / 0 SCCs;
  standalone research 17 classes; headless pin `7d4dcedb...` with all controls).
- Protected production diff `c948725..ecc5450` over main/rendering/lwjgl3/android/assets/
  architecture configuration is empty; `detekt.yml` SHA-256 unchanged.
- Global 18/18 (`3f66bda9...`), regional 163/163 (`0305a74f...`), RG01-PIN `8c543d98...`,
  RG05 `f2d79e49...` (`UNSATISFIED_CONSTRAINTS` retained) pass in the fresh suites.
  Historical Legacy payload re-verified by decompression (32,003,590 bytes, `aadaa5d1...`);
  current Legacy tests 2/2 and retained contract 4/4 pass; cross-revision campaign remains
  deferred to 5.4.3.
- Root `check` (clean worktree): **EXIT=1**, only `:rendering:detekt` failed (7 inherited
  findings). This is not a PASS and blocks no scoped criterion beyond honest reconciliation.

## Limitations

- 5.4.1 remains PARTIALLY_ACCEPTED (A08 BLOCKED, A14 PARTIAL); original 5.4 and parent 5
  remain PARTIALLY_ACCEPTED; 5.3 remains 12 PASS / 13 PARTIAL / 0 NOT_ENFORCED.
- Performance statuses preserved verbatim: `BLOCKED_REPEATABILITY`, `NOT_PROVEN`,
  `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`. No performance gain is claimed.
- Authentic Phase 2B archive, dedicated D-infinity campaign, full Legacy cross-revision
  campaign, optional Hierarchy lake-region mode, full RegionalPartitionQualification,
  Resolution PNG-on, default campaigns and renderer qualification remain unclaimed/deferred
  as recorded in `inherited-limitations.md` and `remaining-debt.md`.

## Archive

Compact evidence archive `rpg-architecture-phase3b4a542-compact.zip` with matching
`.zip.sha256` sidecar at `/Users/redcollar/Desktop/rpg_dev/` (owner's established delivery
location). `manifest.json`/`manifest.sha256` inside the archive close over every payload
file; closure was independently verified after creation (unique paths, exact manifest
match, per-file size/SHA-256, payload count/bytes, manifest SHA-256, ZIP CRC). The exact
archive SHA-256 and compressed size are recorded in the `.sha256` sidecar and the handoff
message, not inside the archive, so this standalone report remains byte-identical to its
archive copy. External 217-file Replay trees are excluded under the documented contract in
`raw/comparisons/external-inventory.json`.
