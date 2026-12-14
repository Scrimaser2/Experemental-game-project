# Reproduction

## Environment

- macOS, x86_64
- Launcher JVM: OpenJDK 24 (Oracle, 24+36-3646); Gradle daemon JVM: Adoptium 21.0.6
- Gradle 9.5.1, Kotlin 2.3.21, Detekt 2.0.0-alpha.3
- Repository root: `/Users/redcollar/Desktop/rpg` (paths in reports are relative)
- No network service, CI or remote execution is involved.

## Commands executed in this phase

```bash
# Baseline
git rev-parse HEAD
git status --short
./gradlew architectureCheck
./gradlew :core:detekt :research:detekt :rendering:detekt :lwjgl3:detekt --continue

# New architecture mechanisms
./gradlew :core:deterministicKernelArchitectureCheck
./gradlew :core:headlessRuntimeQualification

# Residual ownership and Legacy Flow verification
./gradlew :core:test \
  --tests "com.dungeonMaster.terrainresearch.GlobalHydrologyRetainedContractTest" \
  --tests "com.dungeonMaster.terrainresearch.RegionalPartitionContractTest" \
  --tests "com.dungeonMaster.terrainresearch.RegionalDrainageContractTest" \
  --tests "com.dungeonMaster.terrainresearch.RegionalOrchestrationEvidenceContractTest" \
  --tests "com.dungeonMaster.terrainresearch.LegacyFlowCompatibilityTest"

# Renderer scope after the lwjgl3 refactor
./gradlew :lwjgl3:detekt :lwjgl3:terrainRendererArchitectureCheck
```

Additional commands and their results are recorded in `final-report.md` and `static-analysis.md`.

## Evidence locations

| Evidence | Path |
|---|---|
| Detekt baseline XML/SARIF | `research/reports/phase3b4a5/raw/detekt-baseline/` |
| Detekt finding inventory CSV | `research/reports/phase3b4a5/raw/detekt-baseline/finding-inventory.csv` |
| Architecture baseline log | `research/reports/phase3b4a5/raw/architecture-baseline/architectureCheck.log` |
| Checkpoint B JUnit XML | `research/reports/phase3b4a5/raw/junit/checkpoint-b/` |

## Generated directories

Architecture fixtures and headless classes are generated into ignored build directories:
`core/build/tmp/deterministic-architecture-negative/`,
`core/build/tmp/regional-architecture-negative/`, `core/build/classes/kotlin/headlessTest/`.
They never enter a production artifact or the Git index.
