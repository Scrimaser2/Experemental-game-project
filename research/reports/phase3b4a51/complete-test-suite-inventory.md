# Complete test suite inventory (final unfiltered run)

Invocation: `./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test
--rerun-tasks --continue --no-daemon --console plain` at candidate `b13a292`,
exit 0. JUnit XML recounted immediately afterwards (and again after the root
`check` rerun — identical): **432 tests, 67 suites, 0 failures, 0 errors,
0 skipped**. Full XML retained in `raw/final/junit/` (core `test` 46 suites /
287 tests, `researchTest` 7 / 86, rendering 6 / 29, lwjgl3 8 / 30); counts JSON
in `raw/final/junit-inventory.json`.

No tests were added or removed relative to Phase 3B.4a.5 (287/86/29/30): GH25,
RP24 and RD22 strengthen assertions inside existing tests;
`LegacyFlowCompatibilityTest` and the characterization tests are unchanged.
The 15 analyzer unit tests are Python (`tools/architecture/tests`), run by the
mandatory Gradle gate and by `python3 -m unittest discover -s
tools/architecture/tests` (15 passed); benchmark infrastructure tests:
`python3 -m unittest discover -s benchmarks/tests` — 26 passed (unchanged count).

Android: `./gradlew :android:compileDebugKotlin` PASS.
Renderer gate `:lwjgl3:terrainRendererArchitectureCheck` PASS (in
`architectureCheck` final run and standalone).
Root `./gradlew check --continue`: exit 1 solely on the three inherited
aggregate Detekt tasks (see `static-analysis-before-after.md`); all test and
architecture tasks in its graph executed.
