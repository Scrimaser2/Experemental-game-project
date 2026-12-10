# Reproduction commands

Run from the repository root with its configured Gradle/JDK environment.

## Scoped functional and platform verification

```sh
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test --continue --no-daemon --console plain
./gradlew :android:compileDebugKotlin --no-daemon --console plain
python3 -m unittest discover -s benchmarks/tests -v
```

The final observed test XML set contained 152 tests, 0 failures, 0 errors and 0 skipped across 20 XML files. The focused `RegionalTerrainGeneratorTest` run separately reported 11 pass; the nine lake orchestration tests are included in the integrated suite. Android compilation passed with the SDK XML v4 compatibility warning. Benchmark infrastructure unit tests: 26 pass.

## Architecture and static analysis

```sh
./gradlew architectureCheck
./gradlew check
```

`architectureCheck` passed. `check` failed at core Detekt with 272 existing aggregate findings; do not report it as a pass.

## Bounded baseline/candidate characterization

The run used the existing `Phase3A4bRuntimeBenchmark` research harness and `benchmarks/profiles/regional-routing.json`, with the three cases and one sample per mode documented in `performance-observations.md`. The retained raw exports are under `performance/` in the compact ZIP. The full historical benchmark profile was not launched.

## Revision check

```sh
git rev-parse HEAD
git show 3f1115075dffcda0276b7c8e6302c9312f586ad5:core/src/main/kotlin/com/dungeonMaster/geography/RegionalTerrainGenerator.kt | shasum -a 256
shasum -a 256 core/src/main/kotlin/com/dungeonMaster/geography/RegionalTerrainGenerator.kt
```

The generator source hashes are recorded in `baseline-revisions.md`.
