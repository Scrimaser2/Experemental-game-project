# Phase 3B.4a.5.5 final report

Scoped verdict: `PHASE_3B4A55_RENDERING_COMPLEXITY_REDUCTION_AND_QUALIFICATION_COMPLETE` (all mandatory rows PASS; see `acceptance-matrix.md`).

## 1. Acceptance

R01-R24 are row-derived in `acceptance-matrix.md`; counts and any non-PASS reason are stated there. This is a scoped 5.5 verdict only. The parent Phase 3B.4a.5 remains `PARTIALLY_ACCEPTED`, the 5.4.4 closeout keeps its F12 PARTIAL and H01 owner decision, and the original 5.4 A01-A22 matrix keeps its ten PARTIAL rows (`parent-acceptance-status.md`). Performance statuses stay verbatim: routing `BLOCKED_REPEATABILITY`, lake `NOT_PROVEN`, owner-approved deferral to Phase 3B.4a.6 - no promotion and no performance claim.

## 2. Revisions

- Start: `b7e21204e3d6901b349fd11a35402ae1c603f631`, equal to remote main at check time; the owner tree `/Users/redcollar/Desktop/rpg` was preserved untouched (its pre-existing untracked files were not removed).
- Branch: `phase3b4a55-rendering`, implementation commits `f36b08f`, `19eb78b`, `435a576`, `3851844` (final implementation revision).
- Evidence: the commit containing this report; its full SHA and the archive hashes are recorded in the delivery receipt beside the archive (a commit cannot embed its own identity).
- Push: not performed; no authorization for this phase's push was given at delivery time.

## 3. Detekt

Seven scopes: `:core:detektMain` 0, `:core:detektResearch` 0, `:core:detekt` 0, `:research:detekt` 0, `:rendering:detekt` **7 -> 0**, `:lwjgl3:detekt` 0, `:android:detekt` 0, with the unchanged config (`2e554be1...`). The seven REN identities, their before metrics and after locations are in `rendering-finding-ledger.csv`; the intermediate checkpoint after the menu extraction still showed exactly the six TileResolver findings. The 185 original research IDs remain resolved in the untouched original ledger.

Metric delta: `MenuScreen.kt` 202 -> 211 lines (13 -> 17 functions); `TileResolver.kt` 278 -> 198 lines (17 -> 13 functions, 2 -> 1 types) plus new `TerrainTilePainter.kt` 192 lines. Total touched lines increase (+121); **no LOC reduction is claimed**.

## 4. Native CPU pixels

19 cases: four full 5600x5600 source-sized maps (seeds 24301, 285101, 229668, 57808/0xE1D0) and fifteen small real-domain fixtures (sizes 3, 8, 16, 32, 48 x seeds 1, 7, 42). Expected output count = actual output count = 19 per side, all families present.

- Every canonical decoded-RGBA digest equals the immutable baseline plan; 0 differing pixels.
- The candidate's 19 PNG files are byte-identical to the reference's.
- Two independent reference runs are byte-identical (whole capture trees equal).
- An independent Python standard-library decoder reproduces every digest, including all four full maps.
- World input digest unchanged before/after every render; borrowed atlas unchanged and undisposed.
- Targeted fixtures: `TileResolverLandnessTest` proves center reproduction, border clamping, exact affine bilinear sampling, neighbor midpoints and range preservation without restating the implementation formula.
- Negative controls N01-N05 (mutation, swapped rows, wrong resolution, missing capture, stale receipt) are rejected both in the JUnit harness and with the external PNG comparator.

## 5. Real GL runtime

Real LWJGL3/GLFW OpenGL context on the Apple M1 Pro driver (`OpenGL 2.1 Metal - 90.5`), real assets, production `Main`, hidden window. Ten captures including the initial menu, empty and typed seed dialog, first world frame, panned world, resized world (1280x720), returned menu, reopened dialog, the time-seeded world frame (nondeterministic, excluded) and the final menu.

- Candidate vs reference: all nine deterministic framebuffer captures exactly equal (SHA-256 and sampled colors), zero problems; an independent decode of the world frame shows zero differing pixels.
- Navigation: right button rejected; Enter opens the dialog; editing/backspace/cap/Escape/reopen semantics asserted; typed seed 24301 carried into `WorldMapScreen`; drag moved the camera and scroll changed zoom; Escape and click return paths; repeat start and close.
- Ownership: replaced world texture deleted exactly once, Nearest filters, menu stage program deleted while shared batch stays alive, all handles and the atlas pixmap released at dispose, no GL errors.
- Limits: synthetic events through the real input processor, one GPU/driver, no Android device (compile only). The 3D terrain viewer has no bounded runtime scenario in this revision, so no native viewer claim is made.

## 6. Tests, architecture, tooling, root check

- Baseline 470 testcase identities / 72 suites retained exactly; 9 new tests are additive (RenderQualification 3, Landness 4, Ownership 2), total 479 / 75. Zero failures/errors/skips. Android debug+release compile only (no device).
- Architecture: `architectureCheck` exit 0 on the exact revision; combined graph 816 classes (813 + 3 extracted renderer classes), 12 exact packages, 30 package edges, 0 exact and 0 logical SCCs unchanged; module direction, root layout and all negative fixtures pass; headless pin recomputed to `7d4dcedb...` with its six controls. Details in `architecture-qualification.md`.
- Python tooling: 59 architecture tests, 26 benchmark tests and 58 research tests pass (the documented baseline counts).
- Public ABI: source-level public signatures identical; only a Kotlin-internal mangled overload and synthetic accessors differ.
- Root check: actual `./gradlew check --continue --no-daemon --console plain` exit 0, no failed task; the headless pin and its six negative controls were re-executed inside it (`root-check-verification.md`).

## 7. Remaining debt

H01 and C4 stay open and separate, as do the research wrapper audit residuals. No parent promotion, no new performance claims, no 5.4.5. Next phase is 5.6 integrated architecture/root qualification. Details in `remaining-debt.md` and `handoff-to-phase3b4a56.md`.

## 8. Archive

- Archive: `~/Desktop/rpg_dev/rpg-architecture-phase3b4a55-compact.zip` (with `.sha256` and `.delivery-receipt.json` beside it).
- The SHA-256, byte size, payload count, manifest hash and independent verification result are recorded in the delivery receipt and cannot be embedded inside the archive they describe. The payload is this report directory plus `manifest.json` and `manifest.sha256`.
- Standalone byte-identical copies of this report, `acceptance-matrix.md` and `rendering-finding-ledger.csv` are in `~/Desktop/rpg_dev/phase3b4a55-standalone/`.
- Large raw captures (CPU/GL PNGs, ~350 MB) stay external; `external-inventory.json` records every file's path, size, SHA-256, tree digest and regeneration command.
