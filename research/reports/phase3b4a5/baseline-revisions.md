# Phase 3B.4a.5 baseline revisions

## Repository state at start

| Item | Actual value |
|---|---|
| Local HEAD | `1bcf1398add879d5164b49284aa1b6e21ba517f0` |
| Branch | `main` |
| Remote | `git@github.com:Scrimaser2/Experemental-game-project.git` |
| Working tree | One untracked file: `research/reports/phase3b4a3/final-report — копия.md` (preserved, not touched) |
| Staged / modified | None |

The expected starting evidence revision `1bcf1398add879d5164b49284aa1b6e21ba517f0` matches HEAD exactly.
The previous verification revision `f3168e7f0bfa0fd0ef3b3a2805c6dc8948028826` is an ancestor
(`git log`), the last production hydrology revision `3a353d3c30d59e4b4f032f7037a88db8f93410b2` is an
ancestor of it, and `821925702764c933b3aff5275adfd05e13994f25` is the previous decomposition evidence
revision. No rebase, reset or working-tree cleanup was performed.

## Toolchain

| Tool | Version |
|---|---|
| Launcher JVM | OpenJDK 24 (Oracle, 24+36-3646) |
| Gradle | 9.5.1 |
| Embedded Kotlin (Gradle) | 2.3.20 |
| Project Kotlin | 2.3.21 (`gradle.properties`) |
| Detekt | 2.0.0-alpha.3 |
| Modules | `core`, `rendering`, `research`, `lwjgl3`, `android` |

## Architecture baseline

`./gradlew architectureCheck` at this revision: **PASS** (exit 0).

Compiled `jdeps` scopes discovered by `:core:spatialStreamingArchitectureCheck`:

| Scope | Classes |
|---|---:|
| spatial | 74 |
| streaming | 36 |
| regionalProvider | 2 |
| canonicalTerrain | 21 |
| globalHydrology | 68 |
| geography | 394 |
| regionalGeneration | 121 |

Root check scanned 130 core main+research source files and 834 compiled class files (the previous
phase recorded 827 classes at `3a353d3`; the difference is later production growth, not a scope
regression).

Existing renderer gate: `:lwjgl3:terrainRendererArchitectureCheck` (Phase 3B.4a.2 evidence).

## Detekt baseline (report level)

| Task | Findings |
|---|---:|
| `:core:detektMain` | 92 |
| `:core:detekt` (full) | 238 |
| `:research:detekt` | 18 |
| `:rendering:detekt` | 7 |
| `:lwjgl3:detekt` | 4 |
| Non-overlapping module total | 267 |

This reproduces the historical baseline exactly.

### Reconciliations of the 267 report count

The combined `:core:detekt` run reports 238 findings, while `:core:detektMain` reports 92 and
`:core:detektResearch` reports 167 (92 + 167 = 259). The 21-finding difference is exactly all
`LongParameterList` (16) and `SpreadOperator` (5) findings. Those rules are only reported by the
per-source-set tasks that have a resolved compile classpath; the combined no-classpath analysis does
not report them. They are real findings and must also reach zero.

Distinct finding inventory used for remediation (per-source-set reports):

| Module | Distinct findings |
|---|---:|
| core (main 92 + research 167) | 259 |
| research | 18 |
| rendering | 7 |
| lwjgl3 | 4 |
| **Total** | **288** |

Raw reports: `raw/detekt-baseline/`; machine-readable inventory:
`raw/detekt-baseline/finding-inventory.csv`.

## Functional baseline

The historical functional baseline (427 tests: 282 core, 86 core research, 29 rendering, 30 LWJGL)
is re-established in `complete-test-suite-inventory.md` from the final suite execution of this phase.

## Architecture matrix baseline

`docs/architecture/rule-matrix.md` reports 8 PASS, 13 PARTIAL, 3 NOT_ENFORCED, 1 NOT_RUN for
ARCH-001..ARCH-025. Passing `architectureCheck` does not qualify all 25 rules.

## Preserved historical performance status

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology performance: NOT_PROVEN
```
