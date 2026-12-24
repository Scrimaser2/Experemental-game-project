# Regression checks - Phase 3B.4a.6.1

Executed in `/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/impl`, outside all
measured JVM windows. Logs and exit codes are in
`/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/runs/regression/`.

## Python tooling suites

| Command | Result |
|---|---|
| `python3 -m unittest discover -s benchmarks/tests -v` | 26 tests, OK |
| `python3 -m unittest discover -s tools/architecture/tests -v` | 59 tests, OK |
| `python3 -m unittest discover -s tools/research/tests -v` | 63 tests, OK |
| `python3 -m unittest discover -s tools/rendering/tests -v` | 27 tests, OK |

These are tooling-only suites; the 480 JUnit identities are a separate
Gradle result.

## Gradle task graph

`./gradlew check --dry-run --console plain` exited 0 and produced a 160-task
graph identical (after removing the dry-run `SKIPPED` suffix) to the 5.6
battery graph. The graph is stored separately from execution in
`runs/regression/02-check-dry-run.stdout.log` and
`raw/task-attribution/check-task-ledger.csv`.

## Full root check

`./gradlew check --rerun-tasks --no-build-cache --continue --no-daemon
--console plain --info` exited 0 (`BUILD SUCCESSFUL`, 97 executed tasks).
The 160-task graph outcomes in the detailed log are:

| Outcome | Tasks |
|---|---:|
| EXECUTED | 106 |
| UP-TO-DATE | 18 |
| NO-SOURCE | 30 |
| SKIPPED | 6 |
| FAILED / NOT_OBSERVED | 0 |

The per-task ledger is `raw/task-attribution/check-task-ledger.csv`; it is
derived from individual `> Task :path [OUTCOME]` lines, not from the build exit
code. `research/reports/phase3b4a56/root-task-coverage.csv` remains historical
and is not overwritten.

## JUnit and Android compile

`./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test
:android:compileDebugKotlin :android:compileReleaseKotlin --rerun-tasks
--no-build-cache --continue` exited 0. Fresh XML gives:

| Scope | Tests | Suites | Failures |
|---|---:|---:|---:|
| core/test | 288 | 46 | 0 |
| core/researchTest | 123 | 12 | 0 |
| rendering/test | 39 | 10 | 0 |
| lwjgl3/test | 30 | 8 | 0 |
| **Total** | **480** | **76** | **0** |

Identity comparison against the 5.6 candidate set (`candidate-5.6.json`):
missing 0, added 0, unexpected additions 0, failed/skipped 0, `ok: true`.
Comparison against the older 5.5 set (479 tests) shows exactly the one 5.6
addition, `TilePainterWitnessTest.R12 witnesses match the pinned baseline pixels()`
as expected. Raw:
`raw/junit-identity/candidate-6.1.json` and
`raw/junit-identity/comparison-6.1.json`.

## Detekt

`./gradlew :core:detektMain :core:detektResearch :core:detekt :research:detekt
:rendering:detekt :lwjgl3:detekt :android:detekt --rerun-tasks
--no-build-cache --continue --console plain` exited 0. Report metrics:

| Report | Kotlin files analyzed | Findings |
|---|---:|---:|
| core | 229 | 0 |
| research | 8 | 0 |
| rendering | 13 | 0 |
| lwjgl3 | 21 | 0 |
| android | 1 | 0 |
| **Total** | **272** | **0** |

`docs/architecture/detekt.yml` SHA-256
`2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79` is
unchanged. No `detekt-baseline.xml` and no Detekt suppressions were found.

## architectureCheck

`./gradlew architectureCheck --rerun-tasks --no-build-cache --continue
--no-daemon` exited 0. It records the combined 816-class/12-package/30-edge
graph with 0 exact and 0 logical SCCs, the 229-file/1076-class dependency scan,
module direction, root layout, internal API, production/test isolation,
deterministic kernels and the headless pin, plus all negative fixtures.

## Environment note for the first full-check attempt

The worktree initially had no `local.properties`, so `:android` resolution and
the Android SDK-dependent architecture tasks failed with
`Android SDK location is unavailable` and an unresolved `android.os.Bundle`
external. This is a worktree build-input issue, not a production regression:
the ignored `local.properties` with `sdk.dir=/Users/redcollar/Library/Android/sdk`
was added for the worktree, and the full check then passed. The file is not
part of the delivery and no tracked source was changed.
