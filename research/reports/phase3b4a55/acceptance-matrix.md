# Acceptance matrix

Scoped verdict: `PHASE_3B4A55_RENDERING_COMPLEXITY_REDUCTION_AND_QUALIFICATION_COMPLETE` if all rows PASS.

| ID | Criterion | Status | Evidence |
|---|---|---|---|
| R01 | Correct lineage & preserved owner workspace | PASS | `baseline-revisions.md`; worktree/branch lineage; protected inventory; owner tree untouched |
| R02 | Baseline source/metrics/finding inventory | PASS | 7 identities in `raw/detekt/rendering-baseline.xml` (SHA-256 `a3e41f45...`), source blob identities, config SHA-256 `2e554be1...` |
| R03 | Immutable characterization plan and real asset identity | PASS | `render-qualification-plan.json` captured from untouched baseline before any production edit; per-case keys; atlas/source hashes (font pin in the environment record); expected inventory |
| R04 | MenuScreen REN-01 | PASS | `rendering-finding-ledger.csv`; checkpoint 1 Detekt XML with only six TileResolver findings |
| R05 | Menu keyboard/mouse/seed input | PASS | GL runtime cases M01-M03 in `gl-runtime-qualification.md` |
| R06 | Menu resize/navigation & lifecycle | PASS | GL runtime cases M04-M06 in `menu-runtime-characterization.md` |
| R07 | TileResolver orchestration REN-02 | PASS | `rendering-finding-ledger.csv`; 19-case exact RGBA corpus; world-input digests unchanged |
| R08 | Material REN-03 | PASS | same; exact float order preserved |
| R09 | Transitions REN-04/REN-05 | PASS | same; ordered priority and mask accumulation preserved |
| R10 | Coastlines REN-06/REN-07 | PASS | same; thresholds and NaN fallback preserved |
| R11 | Native CPU maps full corpus | PASS | `native-pixmap-characterization.md`: 4 full 5600x5600 maps exact, 15 small fixtures exact |
| R12 | Additional focused boundary/layer fixtures | PASS | `TileResolverLandnessTest` properties; small worlds with lakes/rivers; layered pass order verified through full-map equality |
| R13 | Pixel comparator and evidence controls | PASS | N01-N05 in `RenderQualificationTest` and `tools/compare_png.py` selfcheck |
| R14 | Native allocation/error and atlas ownership | PASS | `TileResolverOwnershipTest`; atlas digest unchanged around every case |
| R15 | Real GL context and actual assets | PASS | `gl-runtime-qualification.md`: real LWJGL3/GLFW context, Apple M1 Pro / OpenGL 2.1 Metal, real tracked assets, no mock/headless substitution |
| R16 | Real visual runtime differential | PASS | 9 deterministic framebuffer captures exactly equal ref vs candidate (`raw/gl/comparison.json`); time-seed frame excluded explicitly |
| R17 | Real functional runtime navigation | PASS | seed carry, menu/world transitions, clicks/keys/resize/return, repeat and close; no GL errors; see `menu-runtime-characterization.md` |
| R18 | Resource lifecycle and integration | PASS | texture replacement/deletion, shared owners survive, all handles and atlas pixmap released at close; existing GPU/CPU mesh tests retained; terrain viewer has no bounded scenario (documented, no claim) |
| R19 | Seven scopes all zero, no new finding | PASS | seven-scope Detekt XML; config unchanged; original 185 ledger retained |
| R20 | Functional baseline and platform compilation | PASS | 470 baseline identities retained, 9 added (479/75), zero failures/skips; Android debug+release compile (`final-02-tests-android.log` exit 0) |
| R21 | Architecture, boundaries, ABI and pins | PASS | `architectureCheck` exit 0: 816 vs 813 classes (+3 extractor classes), 12 packages/30 edges/0 SCC unchanged, no forbidden module direction; source-level public ABI identical; pins carried unchanged (`architecture-qualification.md`) |
| R22 | Root check | PASS | actual root `check` exit 0, no failed task (`final-05-root-check.log`); first attempt interrupted by a server restart, retained |
| R23 | Historical residuals and no unauthorized performance | PASS | `numerical-pins.md`, `parent-acceptance-status.md`, `remaining-debt.md`; no parent promotion |
| R24 | Durable reproducibility and handoff | PASS | closed manifest/ZIP with raw receipts, scripts and external inventory; standalone copies; handoff to 5.6 (`final-report.md`, `handoff-to-phase3b4a56.md`) |
