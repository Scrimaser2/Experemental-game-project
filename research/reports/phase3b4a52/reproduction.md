# Reproduction

All commands local; no CI/CD, no network-only steps (isolated Gradle
fixtures run `--offline` against the local Gradle cache). Starting point
for the candidate state is implementation commit
`e83deedda47fee0e8ba782fb82f6e63fd2abe54a` on `main` over starting HEAD
`af8a554588db7653153b05f44aa9e00382395e28`; this evidence directory is
committed in the following child commit. Toolchain: Gradle 9.5.1, Kotlin
2.3.21, JDK 24 launcher with Adoptium JDK 21.0.6 test/runtime JVMs as
configured by the build, Python 3.14.

```bash
# Mandatory architecture gates (includes analyzer unit tests and all
# compiled/isolated/headless fixtures described in
# architecture-negative-fixtures.md)
./gradlew architectureCheck
./gradlew :core:logicalDependencyArchitectureCheck
./gradlew :core:spatialStreamingArchitectureCheck
./gradlew :core:deterministicKernelArchitectureCheck
./gradlew :core:internalApiArchitectureCheck
./gradlew :core:productionTestIsolationArchitectureCheck
./gradlew :core:headlessRuntimeQualification   # pinned payload/fingerprint + 8 controls
./gradlew :lwjgl3:terrainRendererArchitectureCheck
./gradlew repositoryGraphArchitectureCheck
./gradlew moduleResolutionArchitectureCheck

# Complete functional suite (final: 432 tests / 67 suites / 0 failures)
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test \
  --rerun-tasks --continue --no-daemon --console plain
./gradlew :android:compileDebugKotlin :android:compileReleaseKotlin
python3 -m unittest discover -s benchmarks/tests -v        # 26 tests
python3 -m unittest discover -s tools/architecture/tests -v # 30 tests

# Differential extraction (from researchTest JUnit XML system-out)
# HYDROLOGY_STATE lines -> 18 lines, sha256 3f66bda915e8…bf41
# RG_DIFF/RG_IDENTITY/RG_AGGREGATE/RG07_CANONICAL -> 163 lines,
#   sha256 0305a74f99a8…c88af   (see raw/final/differential/)

# Static analysis (expected: fails only on inherited findings, counts unchanged)
./gradlew :core:detektMain :core:detektResearch :core:detekt \
  :research:detekt :rendering:detekt :lwjgl3:detekt :android:detekt --continue

# Root check (expected exit 1 solely from the 3 aggregate Detekt tasks)
./gradlew check --continue --console plain
git diff --check
```

AUD-51-06 recount reproduction: count data records (excluding header) and
distinct ordered pairs in
`research/reports/phase3b4a51/raw/baseline/analyzer/class-edges.csv` and
`.../raw/after/analyzer/class-edges.csv` — 2,379 distinct pairs in both,
0 duplicates, 0 self-edges (`raw/audit51-06/class-edges-recount.json`).

Legacy Flow: no new cross-revision run (no Legacy/world-generation
production change; see `ownership-and-legacy-regression.md`). Historical
evidence remains at `b13a292` (SHA-256 `aadaa5d1…7c121` over
32,003,590 bytes, `51c863a` vs `b13a292`).

Archive validation: the compact ZIP is checked with `unzip -t`, its
`manifest.json` paths/sizes/SHA-256 against payloads, companion
`manifest.sha256` against `manifest.json`, and the ZIP SHA-256 against
`rpg-architecture-phase3b4a52-compact.zip.sha256`. Standalone
`phase3b4a52-*` exports under `~/Desktop/rpg_dev/` are byte-identical to
the canonical reports in this directory.
