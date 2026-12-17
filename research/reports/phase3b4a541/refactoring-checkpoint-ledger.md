# Refactoring checkpoint ledger

| Checkpoint | Source commit | Change | Verification before next checkpoint |
|---|---|---|---|
| Start | `dbdc6bf` | Owner tree verified clean except preserved untracked files | `git status`, `git rev-parse HEAD` |
| A | `dbdc6bf` | Inventory, ledger plan, protected scope, reference worktree at `1790b30`, partial worktree at `551c6b7` | Reference TerrainResearch run EXIT=0 |
| B | `4c2e5df` | Comparator `tools/research/compare_artifacts.py` + CMP01–CMP16 controls; harness identity tests | 21 verification tests OK; real artifact smoke comparisons |
| C1 | `4c2e5df` | Phase 2F anchor ownership per (seed, mode); `$ctx.seed` OOM fixed at 4 sites | Reference vs corrected Phase 2F EQUIVALENT; partial OOM reproduced |
| C2 | `cbd6f32` | Harness identity scope v2 over 5 protocol files; Kotlin + shell agreement; external digest verified/rejected | 4 identity controls; wrong-digest negative; correct-digest positive |
| C3 | `4c2e5df` | Compatibility provenance path corrected | Path fixture (actual research source exists, obsolete path absent) |
| D1–D5 | `4c2e5df`, `cbd6f32` | TerrainResearch decomposed into Options/SeedRun/RiverRows/Directions/Report/Summary/Benchmark/Diagnostics; README regression restored (AUD-541-02) | 3-seed PNG-on/off, practical effects and report-from EQUIVALENT; `:core:detektResearch` TerrainResearch 0 |
| E | `cbd6f32` | Bounded real comparisons for all non-Replay families with obtainable inputs | Matrix verdicts EQUIVALENT; Phase 2B compatibility BLOCKED_INPUT |
| F | final evidence commit | Gates, ledger, manifest, ZIP | See `final-report.md` |

Intermediate historical checkpoint XML from the 5.4 partial session remains missing and is not
invented; where unavailable, the ledger uses `551c6b7` as the partial-state commit.
