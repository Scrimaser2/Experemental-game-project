# Baseline revisions

| Role | Revision | Resolution |
|---|---|---|
| Phase start / current HEAD at start | `c948725a517ba3476d31c5811de8da7b3aa8bfa8` | `git rev-parse HEAD` on `main`, matching the 5.4.1 final evidence commit `c948725` |
| 5.4.1 implementation baseline | `cbd6f32729e27630d5056df62d7056f14a142991` | Carried from the 5.4.1 report; no worktree reset performed |
| Start of 5.4.1 | `dbdc6bf52be841a1e3dc799d7c71c8cbfff7ee60` | Carried |
| Independent pre-5.4 reference | `1790b300858d51d7b436705a968cd926c2b4e78c` | Carried |
| Partial 5.4 (not golden) | `551c6b73a373e7601d4db76140ba4af946c44fca` | Carried; explicitly not a reference |
| Qualified 5.3 production implementation | `d1dab3beb5645d17bd627068c8fe87ce426f987a` | Carried |
| Historical Legacy reference | `51c863afd9d615b351a029a9a544373602c4ffbe` | Carried |

The owner worktree was not reset, rebased or cleaned. Two untracked owner items existed at
phase start and were preserved throughout:

- `research/reports/phase3b4a3/final-report — копия.md`
- `worklogs/`

The previous compact archive SHA-256 (`6e88248d580109fcf9301cf4d30bbeddea5abb4717be8b985b63aa5bc4b1f70c`)
and its inventory were verified in 5.4.1; they are historical evidence and were not re-run here.

## Environment

- macOS (darwin), JDK 21 (Gradle toolchain), Kotlin 2.3.21 via Gradle 9.5.1 wrapper.
- `docs/architecture/detekt.yml` SHA-256 at phase start:
  `2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79` (verified with `sha256sum`).
