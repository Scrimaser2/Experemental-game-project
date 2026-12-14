# Complete final test suite inventory

## Functional suites

Executed without filters using `--rerun-tasks --continue --no-daemon --console=plain` against the final source, local Gradle 9.5.1 offline and JDK 21. Complete XML is preserved under `test-results/final-suite/complete-final-rerun/`; per-file SHA-256 entries and the suite summary accompany it.

| Gradle task | XML files | Tests | Failures | Errors | Skips |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 39 | 249 | 0 | 0 | 0 |
| `:core:researchTest` | 7 | 86 | 0 | 0 | 0 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 |
| **Total** | **60** | **394** | **0** | **0** | **0** |

The prior established baseline total was 391 tests. This run has three more: the source checkpoint added two tests since the preceding baseline, and this continuation added one direct `RegionalFlowEvidenceBuilder` test. The complete suite contains the global and regional differential tests, request-order verification, direct drainage and partition fixtures, existing RT/LK contracts and regional orchestration tests.

## Additional verification

- `python3 -m unittest discover -s benchmarks/tests -v`: 26 tests, pass.
- `:android:compileDebugKotlin`: pass; SDK reported an XML version 4 warning.
- `architectureCheck`: pass.
- `:lwjgl3:terrainRendererArchitectureCheck`: pass.
- `:core:detektMain`: fail with 92 findings; no new normalized identities.
- `:core:detekt`: fail with 238 findings; no new normalized identities.
- Root `check`: fail on Detekt findings; other independently executed gates pass.

The exact final XML SHA-256 manifest is `test-results/final-suite/complete-final-rerun/xml-sha256.txt`. Differential XML and observation files are also preserved under `characterization/final-current-source/`.
