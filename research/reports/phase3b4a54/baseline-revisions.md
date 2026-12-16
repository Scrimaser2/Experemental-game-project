# Phase 3B.4a.5.4 baseline revisions

| Revision | Meaning |
|---|---|
| `1790b300858d51d7b436705a968cd926c2b4e78c` | Expected starting HEAD / Phase 3B.4a.5.3 evidence HEAD — verified actual `git rev-parse HEAD` and branch `main...origin/main` |
| `d1dab3beb5645d17bd627068c8fe87ce426f987a` | Last tested Core implementation |
| `3e65efcc9b1435d20ca2223806581c38dfcb74aa` | Checkpoint G (5.3) |
| `c50cae5ced238f5b1be29a4b72258b5acb3bf236` | Checkpoint F (5.3) |
| `1982aa02aef3461218c807bd522c7832e2ea7edb` | Checkpoint E (5.3) |
| `783ebf4f3854ad467d10b19abf46803244f03522` | Checkpoint D (5.3) |
| `728d255119a03c81c14f07751d9561b94bd0d15f` | Checkpoint C (5.3) |
| `881e5d690bea993aa9d3b44d221e3edbcc43cde8` | Checkpoint B (5.3) |
| `cb0d59d06ee9489f71e5e2b9b5e729350ec33e2f` | AUD-52 enforcement A0 |
| `b16fdeb72e9c53bf800bb3f123fd1069336c1613` | Phase 3B.4a.5.2 evidence |
| `af8a554588db7653153b05f44aa9e00382395e28` | Phase 3B.4a.5.1 evidence |
| `b13a29284f946c8d7c65715d395a09235ef4ec2d` | Historical Legacy candidate |
| `51c863afd9d615b351a029a9a544373602c4ffbe` | Historical Legacy Flow reference |

Working tree at start: clean except unrelated untracked copy under `research/reports/phase3b4a3/` (preserved untouched).
Baseline worktree: detached at `1790b30` in task-owned external temp dir (`rpg-baseline54`), for baseline/candidate runner comparisons. Never used to overwrite owner tree.

## Reproduced baseline (this phase, raw XML in `raw/baseline/`)

| Scope | Findings | Target |
|---|---:|---:|
| `:core:detektMain` | 0 | 0 |
| `:core:detektResearch` | 167 | 0 |
| `:core:detekt` aggregate | 156 | 0 |
| `:research:detekt` | 18 | 0 |
| `:rendering:detekt` | 7 | 7 unchanged |
| `:lwjgl3:detekt` | 0 | 0 |
| `:android:detekt` | 0 | 0 |

Aggregate-vs-research delta = 11 (6 LongParameterList + 5 SpreadOperator), matching prompt §4.
Toolchain: OpenJDK 24, Gradle 9.5.1, Kotlin 2.3.20 (from `./gradlew --version`). Detekt config unchanged: `docs/architecture/detekt.yml`.
