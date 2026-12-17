# Baseline revisions

| Revision | Role | Actual use in this continuation |
|---|---|---|
| `dbdc6bf52be841a1e3dc799d7c71c8cbfff7ee60` | Expected start (main, partial evidence manifest) | Verified actual starting HEAD of the owner tree |
| `551c6b73a373e7601d4db76140ba4af946c44fca` | Partial 5.4 research implementation | Source audit and regression reproduction only; **not** a scientific golden reference |
| `1790b300858d51d7b436705a968cd926c2b4e78c` | Independent pre-5.4 reference | All baseline research comparisons (`git worktree` at `/private/var/folders/.../opencode/rpg-541-ref`) |
| `d1dab3beb5645d17bd627068c8fe87ce426f987a` | Qualified 5.3 production implementation | Production lineage reference; no production change in this continuation |
| `b13a29284f946c8d7c65715d395a09235ef4ec2d` | Earlier historical Legacy candidate | Not re-executed; historical evidence only |
| `51c863afd9d615b351a029a9a544373602c4ffbe` | Historical Legacy reference | Historical artifact identity check |

Starting state verified by `git status --short --branch` and `git rev-parse HEAD`:
`## main...origin/main`, HEAD = `dbdc6bf`. The only untracked entries were the
unrelated `research/reports/phase3b4a3/final-report — копия.md` (preserved exactly) and
a local `worklogs/` directory.

Implementation commit of this continuation: `4c2e5df` (see final report for the exact SHA
after any later checkpoint commits). Evidence commits are separate.
