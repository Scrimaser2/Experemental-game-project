# Baseline revisions and lineage

Date: 2026-12-21. Continuation of Phase 3B.4a.5.4.4 (not a new 5.4.5).

| Role | Revision | Verified |
|---|---|---|
| Start of this closeout | `ab7f2878fd8e444af5d5cd47a959b20c7770a330` (5.4.4 evidence, remote main at last check) | local commit, branch base |
| Closeout working branch | `phase3b4a544-closeout`, worktree `~/.codex/worktrees/phase3b4a544-closeout` | created from the start revision, no reset/clean/rebase |
| 5.4.4 implementation | `9af723178cf5879ff206e86d99399fd03520679e` | research source identical to the candidate tree |
| Independent pre-5.4 scientific reference | `1790b300858d51d7b436705a968cd926c2b4e78c` | campaigns C1-C3 reference side |
| Replay pre-decomposition reference | `c948725a517ba3476d31c5811de8da7b3aa8bfa8` | source case-list extraction |
| Replay candidate generation | `c1dba860f053918bcc9868ce5473b16d41ec2417` | case-list cross-check, retained trees |
| Legacy historical reference | `51c863afd9d615b351a029a9a544373602c4ffbe` | fresh Legacy run |
| 5.4.2 evidence | `7c327f907754101dd007781efc8e12ecadc347ee` | historical |

The owner worktree `/Users/redcollar/Desktop/rpg` was read-only throughout: its two
untracked entries (`worklogs/` and one historically named report file) were left
untouched. No push was made; the delivery receipt is not marked pushed.

## Protected inventory verified unchanged

- `docs/architecture/detekt.yml` SHA-256
  `2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`.
- `core/src/main`, `rendering`, `lwjgl3`, `android`, `assets`, architecture rules
  and thresholds: no tracked change (`git diff --stat` empty for them).
- 185 original research finding IDs remain `RESOLVED_STATIC`; the original ledger
  is referenced by exact path and content hash, not rewritten.
- Seven Rendering Detekt identities unchanged (see `static-analysis-before-after.md`).
- Test baseline 470 functional tests / 72 suites retained, plus this phase's new
  Python tooling tests (which are not part of the Gradle suites).
- Architecture 813 classes / 12 packages / 30 edges / 0 SCC.
- 5.3 matrix stays 12 PASS / 13 PARTIAL / 0 NOT_ENFORCED.
- Performance statuses remain exactly `BLOCKED_REPEATABILITY`, `NOT_PROVEN`,
  `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`.

## Changes in this closeout

Tracked source change: Python research tooling only -
`tools/research/verify_campaign_scope.py` and
`tools/research/tests/test_verify_campaign_scope.py` (both new). No Kotlin/Java
production or research source, no build script, no policy and no threshold changed.
Evidence is added under `research/reports/phase3b4a544-closeout/`; the 5.4.4
evidence directory is untouched.
