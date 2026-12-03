# Quality gates and reproduction

## Commands

```bash
./gradlew architectureCheck
./gradlew check --continue --no-parallel --max-workers=1
./gradlew :android:compileDebugKotlin :android:compileReleaseKotlin :lwjgl3:compileKotlin
./gradlew :core:terrainPhase3A4bRuntimeBenchmark -PresearchArgs='research/build/artifacts/phase3b4a1-after 1' --no-parallel --max-workers=1
```

`architectureCheck` scans the core production/research source set and compiled core classes, resolves core compile/runtime artifacts and JAR entries, checks project component direction on production classpaths (Android debug/release compile/runtime included), and checks the root allowlist. It reported 64 core source files and 534 compiled classes in the final run.

Every module's `check` depends on Detekt. Kotlin production and research sources are analyzed with thresholds in `docs/architecture/detekt.yml`. Findings are fail-closed. No baseline/suppressions were generated. `research/reports/phase3b4a1/static-analysis.md` gives the exact current ledger.

## Results

- `architectureCheck`: PASS.
- Core, researchTest, rendering and lwjgl3 test XML from the completed run: 277 tests, 0 failures, 0 errors, 0 skipped.
- Android lint completed (SDK XML v4 warning from installed tools); debug/release Kotlin compile tasks had no reported errors in the Gradle run.
- Full `check`: FAIL. Detekt reported 331 findings. The first run also caught a stale bootstrap constructor reference; that source error was corrected, then `:lwjgl3:compileKotlin`, `:lwjgl3:test`, `:rendering:test`, `:core:test`, and `architectureCheck` were rerun. A full `check` after this compile correction was not repeated; it is expected to remain red on Detekt.
- Negative architecture fixtures: NOT_RUN / not implemented.
- Headless isolated runtime fixture: NOT_RUN.
- Graphical acceptance: NOT_RUN. `runTerrainViewer` launched a Java/LibGDX process, but no viewer window was available through the desktop UI inventory; the process was then stopped. See final report.

The recorded results do not claim that documentation or the passing module gate proves all architecture rules.
