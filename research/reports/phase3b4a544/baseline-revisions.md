# Baseline revisions and protected inventory

Date: 2026-12-21. Task worktree: `~/.codex/worktrees/phase3b4a544/impl`,
branch `phase3b4a544-impl`, created from `8915914` (5.4.3 final evidence).

## Revisions verified locally (`git cat-file -t` = commit)

| Revision | Role |
|---|---|
| `7c327f907754101dd007781efc8e12ecadc347ee` | 5.4.2 evidence, 5.4.3 start |
| `33f4f222c2a114f59795f0e6a364f3a48ce3b4bc` | 5.4.3 source identity v2 and fail-closed comparator |
| `c1dba860f053918bcc9868ce5473b16d41ec2417` | final 5.4.3 implementation, LAKE_SOURCE_PARENT width fix |
| `8915914c40eb08776b7f50579a0fd005f8d7a131` | final 5.4.3 evidence manifest |
| `c948725a517ba3476d31c5811de8da7b3aa8bfa8` | clean pre-Replay-decomposition reference |
| `1790b300858d51d7b436705a968cd926c2b4e78c` | independent pre-5.4 scientific reference |
| `51c863afd9d615b351a029a9a544373602c4ffbe` | historical Legacy reference |

`HEAD` descends from `8915914`. The owner worktree `/Users/redcollar/Desktop/rpg`
(`main`) was read-only in this phase; its two untracked entries (`worklogs/` and one
historically named report file) were left untouched. No reset, clean or destructive
command was used.

## Protected inventory (verified unchanged in this phase)

- protected production paths: `core/src/main`, `rendering`, `lwjgl3`, `android`,
  `assets`, architecture rules and thresholds;
- Detekt configuration SHA-256
  `2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`;
- ledger 185 original research identities, all `RESOLVED_STATIC`; original fields
  unchanged;
- seven Rendering Detekt identities: `MenuScreen.show` ×1; `TileResolver`
  `resolvePixmap` ×1, `materialTile` ×1, `drawTransitions` ×2, `drawCoastlines` ×2;
- 461 baseline functional test identities (core 288/46, researchTest 114/11,
  rendering 29/6, lwjgl3 30/8; 71 suites; zero failures/errors/skips at baseline).

## Implementation diff scope this phase

Research source/tests/tooling only: `tools/research/compare_artifacts.py`,
`tools/research/policies/terrain-hierarchy-phase3a2b-replay.json`,
`tools/research/tests/test_compare_artifacts.py`,
`core/src/research/kotlin/.../ReplayProvenance.kt`,
`core/src/researchTest/kotlin/.../ReplayProvenanceCaptureTest.kt`, plus evidence in
`research/reports/phase3b4a544/`. No production gameplay/hydrology/rendering file is
modified.

## Preserved statuses

- 5.3 matrix: 12 PASS / 13 PARTIAL / 0 NOT_ENFORCED (unchanged).
- Performance: routing `BLOCKED_REPEATABILITY`, lake `NOT_PROVEN`,
  `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6` (unchanged; no performance campaign).
- Original Phase 5.4 parent: remains PARTIAL pending the historical Phase 2B
  authentication or an explicit owner decision (H01).
