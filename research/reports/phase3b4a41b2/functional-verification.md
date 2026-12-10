# Functional and architecture verification

## Tests and platform compilation

The functional suites were rerun with `--rerun-tasks`; no cached test result was counted.

| Module/task | Tests | Result |
|---|---:|---|
| core `test` | 221 | 221 passed, no failures/errors/skips |
| core `researchTest` | 84 | 84 passed, no failures/errors/skips |
| rendering `test` | 29 | 29 passed, no failures/errors/skips |
| lwjgl3 `test` | 30 | 30 passed, no failures/errors/skips |
| **Total** | **364** | **All passed** |

Android `:android:compileDebugKotlin` completed successfully. Detailed XML test output, test summary and compiler log are retained under `tests/`.

## Architecture and static analysis

`./gradlew architectureCheck` passed. The log reports 97 core main/research source files and 674 compiled classes scanned, module direction and root layout validated, no graphics dependencies in core compile/runtime classpaths, and spatial generation checks over 74 spatial, 36 streaming, 2 regional-provider, 21 canonical-terrain and 75 regional-generation classes. Four negative fixture categories were detected: research dependency, workspace publication dependency, orchestration dependency and forbidden logical cycle.

`./gradlew check` exits nonzero only because Detekt reports inherited findings: core full 272, core main 126, lwjgl3 4, rendering 7 and research 18. The identity comparison against the exact C source baseline found 0 new and 0 removed findings in every scope (272/272 core full and 126/126 core main were shared). The benchmark helper refactor after measurement prevented adding a new finding.
