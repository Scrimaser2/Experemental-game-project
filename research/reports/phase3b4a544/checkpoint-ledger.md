# Checkpoint ledger (append-only)

Date: 2026-12-21. Task worktree `~/.codex/worktrees/phase3b4a544/impl` on
`phase3b4a544-impl` from `8915914`. Every entry records the actual command/args,
input/output identity, exit and reason where a log or receipt exists.

| # | Checkpoint | Command / inputs | Output identity | Exit | Reason |
|---:|---|---|---|---:|---|
| 1 | Owner state protected | `git status --short` in `/Users/redcollar/Desktop/rpg` | only pre-existing untracked `worklogs/` and one historical report file | n/a | owner work preserved; no reset/clean |
| 2 | Task worktree | `git worktree add …/phase3b4a544/impl -b phase3b4a544-impl 8915914` | worktree at `8915914` | 0 | isolate task from owner tree |
| 3 | Refs verified | `git cat-file -t` for 7c327f9, 33f4f22, c1dba86, 8915914, c948725, 1790b30, 51c863a | all commits | 0 | start from actual evidence |
| 4 | Original comparator reproduced | `git show c1dba86:tools/research/compare_artifacts.py` | blob `03e69fea…`, SHA-256 `8d50a99c…` | 0 | probe against exact original |
| 5 | Original policy reproduced | `git show c1dba86:tools/research/policies/terrain-hierarchy-phase3a2b-replay.json` | blob `479aa6af…`, SHA-256 `2b8fae8f…` | 0 | probe against exact original |
| 6 | P01–P09 original | `run_aud543_probes.py` | `raw/probes/probe-receipts.json` | n/a | original exits 0,0,0,0,2,0,0,0,0 |
| 7 | P01–P09 repaired | same runner, repaired comparator/policy | same receipt | n/a | repaired exits 0,2,2,2,2,1,1,2,2 |
| 8 | Python controls | `python3 -m unittest discover -s tools/research/tests` | 43 tests OK | 0 | all registered policies validate too |
| 9 | Replay gzip revalidation | repaired comparator on retained gzip pair with exact pins | `raw/comparisons/replay-gzip.json` | 0 | QUALIFIED, 0 normalized diffs, 4 raw byte differences |
| 10 | Replay full revalidation | repaired comparator on retained full pair with exact pins | `raw/comparisons/replay-full.json` | see file | 217 common science files + candidate sidecar |
| 11 | Kotlin provenance tests | `:core:researchTest --tests "*ReplayProvenanceCaptureTest*" --tests "*ReplayDecompositionCharacterizationTest*"` | 9 + 12 tests, 0 failures | 0 | typed Git failure semantics |
| 12 | Detekt core | `:core:detektMain :core:detektResearch :core:detekt` | first run 1 issue (complexity); repaired then rerun | 1→see log | no suppression added |
| 13 | D-infinity independent reconstruction | `dinf_verify_observations.py` on retained stream | `raw/observations-dinf-verify.json` | 0 | 17 cases, 216,754 OPT/REF each, exact per-case equality |
| 14 | Legacy retained verification | `xz -dc … \| sha256sum` and digest parse | `aadaa5d1…`, three documented cases | 0 | carried evidence, fresh logs empty |
| 15 | Phase 2B inputs | sha256 of six regen inputs + manifest | see `phase2b-current-characterization.md` | 0 | 200 unique formula seeds; compatibility CSVs identical |
| 16 | Code commit | `git commit` of five implementation files | `9af723178cf5879ff206e86d99399fd03520679e` | 0 | implementation freeze before gates |
| 17 | Detekt core retry | `:core:detektResearch` after complexity refactor | `raw/logs/detekt-core-research-retry2.log` EXIT=0; report XML 0 errors at 14:26 | 0 | no suppression; capture split into gitSnapshot/readTrackedFiles |
| 18 | Final gate script | `run_final_gates_544.sh` | `raw/logs/gates-summary.txt` | n/a | detekt 1 (7 rendering), functional 1 (missing Android SDK at that moment), architecture 1 (same), tools 0/0/0, root check 1 (rendering only) |
| 19 | Architecture retry | `architectureCheck --rerun-tasks` after `local.properties` | `raw/logs/architecture-retry.log` | 0 | 813/12/30/0, all fixtures detected |
| 20 | Functional retry | full test/compile gate after `local.properties` | `raw/logs/functional-retry.log`, `raw/junit/*-retry.json` | 0 | 411+29+30 tests, 0 failures; Android debug+release compiled |
| 21 | Pins recomputed | `verify_pins.py` on fresh researchTest XML | `raw/pins-verify.json` | 0 | global/regional/RG05/RG07 match; RG01 by passing test; headless pin = SHA of HEADLESS_RESULT |
| 22 | Resolution PNG-on two-side | `:core:terrainResolutionResearch --count=1 --png=true` at `1790b30` and `9af7231` | `raw/comparisons/resolution-png.json` (raw mismatch), `resolution-png-deterministic.json` (EQUAL) | 0 | 60 artifacts each; 57 deterministic artifacts equal; two timing charts + report line differ |
| 23 | Full Replay revalidation | exact pins on retained full pair | `raw/comparisons/replay-full.json` | 0 | QUALIFIED, 0 normalized diffs, 4 raw differences typed, 14/14 transfer scope, adapter 25,674 reference rows / 0 candidate |

Entries continue in subsequent commits; this file is append-only.
