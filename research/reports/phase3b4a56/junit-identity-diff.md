# JUnit identity diff (5.5 -> 5.6)

Baseline: the 5.5 final raw JUnit XML (`raw/junit-final`, rebuilt into exact identities).
Candidate: the 5.6 test battery XML (`raw/verification/04-tests.junit`, staged into the same module layout).

| Scope | 5.5 baseline | 5.6 candidate | Missing | Added |
|---|---:|---:|---:|---:|
| `core/test` | 288 / 46 suites | 288 / 46 | 0 | 0 |
| `core/researchTest` | 123 / 12 | 123 / 12 | 0 | 0 |
| `rendering/test` | 38 / 9 | 39 / 10 | 0 | +1 test, +1 suite |
| `lwjgl3/test` | 30 / 8 | 30 / 8 | 0 | 0 |
| **Total** | **479 / 75** | **480 / 76** | **0** | **1** |

Added identity: `rendering/test	com.dungeonMaster.generation.TilePainterWitnessTest	R12 witnesses match the pinned baseline pixels()`.
Failed, errored or skipped identities: none (`failedOrSkipped: []`, `ok: true`).

`:research:test` is executed by the root `check` graph but was never part of the 479-identity control set, so it is not diffed here; the root check exited 0.

Machine-readable: `raw/junit-identity/{baseline-5.5.json,candidate-5.6.json,comparison.json}`.
