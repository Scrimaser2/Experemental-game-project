# Start point, revisions and isolation

## Verified start point (B01)

| Role | Expected | Observed |
|---|---|---|
| 5.5 implementation | `385184449094e94d664acf456fab325a40613d25` | ancestor of HEAD: yes |
| 5.5 evidence | `a6c99d69a6514282d20eb84121b55a55864dba1c` | ancestor of HEAD: yes |
| 5.6 implementation | `656605eee1a26a0291c446c86502ca2a6b1488c3` | ancestor of HEAD: yes |
| 5.6 evidence / observed main | `00271df00ace3074c6c4ee8021ebed44d3897aeb` | `origin/main` and local `main` after fetch; HEAD of the new branch |
| Start revision tree | - | `a6f08b4ad40d72330cbc3f27e53b9f330e56981f` |

`git fetch origin main` did not move `origin/main` (still `00271df`), so no
remote delta was introduced and no rebase was needed. The worktree contains no
production diff against the start revision (`git status --short` shows no
tracked modifications).

## Isolation

| Purpose | Location |
|---|---|
| Owner tree (untouched) | `/Users/redcollar/Desktop/rpg`, branch `main` |
| Implementation + reports | `/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/impl`, branch `phase3b4a61-performance-baseline` |
| Clean source snapshot of the start revision | `/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/source-snapshot` (`git archive`) |
| Run directory (raw data, logs, deliveries) | `/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/runs` |

No `reset --hard`, `clean -fd`, push, merge, VPS connection, archive transfer or
global host setting change was performed. The owner's pre-existing untracked
files (`worklogs/` and one historical report with a non-breaking-space file
name) were preserved.

## Relevant revisions for performance

The historical A/B/C revisions remain exactly as predeclared - see
`historical-routing.md`. The current HEAD is not assigned the C role.
