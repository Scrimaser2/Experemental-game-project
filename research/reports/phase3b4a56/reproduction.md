# Reproduction

All commands are run from a clean worktree at the fixed revision unless the row says otherwise.
Gradle runs are sequential; no two test commands share a database or build directory.
`<raw>` is an external output directory; the delivered copies are under `raw/`.

## Environment

JDK 21 toolchain (Gradle daemon), Gradle 9.5.1 wrapper, Kotlin 2.3.20, Python 3.14.7, macOS 26.3.1
arm64 (JVM x86_64 under Rosetta), `local.properties` with `sdk.dir` present and ignored.

## Build and gates

| Purpose | Command |
|---|---|
| Task inventory | `./gradlew tasks --all` |
| Root graph without execution | `./gradlew check --dry-run` |
| Detekt, seven scopes | `./gradlew :core:detektMain :core:detektResearch :core:detekt :research:detekt :rendering:detekt :lwjgl3:detekt :android:detekt --rerun-tasks --no-build-cache --continue` |
| Tests and Android compile | `./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test :android:compileDebugKotlin :android:compileReleaseKotlin --rerun-tasks --no-build-cache --continue` |
| Architecture gate | `./gradlew architectureCheck --rerun-tasks --no-build-cache --continue --no-daemon` |
| Root gate | `./gradlew check --rerun-tasks --no-build-cache --continue --no-daemon` |
| Real GL runtime | `./gradlew :lwjgl3:glRuntimeQualification -PglQualificationOutput=<dir> --no-daemon` (run attached to the desktop session; a background-launched process may have no GLFW monitor) |

## Python tooling

```sh
python3 -m unittest discover -s tools/architecture/tests -v
python3 -m unittest discover -s benchmarks/tests -v
python3 -m unittest discover -s tools/research/tests -v
python3 -m unittest discover -s tools/rendering/tests -v
```

## GL report qualification

```sh
# report-data mode (no PNGs)
python3 tools/rendering/verify_gl_qualification.py <reference.json> <candidate.json>

# full mode (PNG bytes, decoded pixels, first difference)
python3 tools/rendering/verify_gl_qualification.py <reference.json> <candidate.json> \
  --mode full --reference-png-dir <dir> --candidate-png-dir <dir> \
  --reference-revision <rev> --candidate-revision <rev> \
  --receipt <receipt.json> --json-out <result.json>
```

Exit codes: 0 = declared mode succeeded, 1 = valid reports that differ, 2 = invalid input.
The plan `tools/rendering/gl-qualification-plan.json` is pinned by its `.sha256` sidecar and is
applied before any report is read.

## Numerical pins

```sh
python3 research/reports/phase3b4a544/verification-scripts/verify_pins.py <core/researchTest results> <out.json>
```
Use the module layout `core/test` + `core/researchTest` so the RG01 assertion can be located.

## Campaign-scope wrapper

```sh
python3 raw/wrapper-controls/reproduce_wrapper_risks.py <tools/research> <label>
```

## Evidence packaging

```sh
python3 verification-scripts/package_evidence.py package . <zip> \
  --verdict PHASE_3B4A56_INTEGRATED_ARCHITECTURE_AND_ROOT_QUALIFICATION_COMPLETE \
  --implementation-commit 656605eee1a26a0291c446c86502ca2a6b1488c3 \
  --phase-start-commit a6c99d69a6514282d20eb84121b55a55864dba1c \
  --external-artifacts external-inventory.json
python3 verification-scripts/package_evidence.py verify . <zip> --standalone final-report.md acceptance-matrix.md architecture-qualification-matrix.md audit-finding-ledger.csv
```
