# Static analysis

## Configuration (verified, unchanged)

`docs/architecture/detekt.yml`, `buildUponDefaultConfig = true`, Detekt 2.0.0-alpha.3.
Complexity thresholds: CyclomaticComplexMethod 15, CognitiveComplexMethod 15, LongMethod 50,
LargeClass 300, LongParameterList 8, NestedBlockDepth 4, TooManyFunctions 25 per file /
20 per class. No baseline entry was added, no rule was disabled and no threshold changed.
`core/detekt-baseline.xml` is configured but no baseline was expanded.

## Baseline inventory

| Task | Findings |
|---|---:|
| `:core:detektMain` | 92 |
| `:core:detekt` (combined) | 238 |
| `:core:detektResearch` | 167 |
| `:research:detekt` | 18 |
| `:rendering:detekt` | 7 |
| `:lwjgl3:detekt` | 4 |
| Non-overlapping module total (as reported) | 267 |
| Distinct findings across per-source-set reports | 288 |

### Why 267 and 288 are both true

The combined `:core:detekt` run does not report `LongParameterList` (16) or `SpreadOperator` (5),
which the per-source-set tasks with a resolved compile classpath do report. 267 + 21 = 288.
The combined task is still failing (238 issues), so both counts are blockers.

### Distribution by rule (distinct findings)

| Rule | Count |
|---|---:|
| CognitiveComplexMethod | 95 |
| CyclomaticComplexMethod | 79 |
| LongMethod | 53 |
| NestedBlockDepth | 24 |
| LongParameterList | 16 |
| LargeClass | 11 |
| SpreadOperator | 5 |
| TooManyFunctions | 5 |

No `UnusedImport`, `MagicNumber` or style findings: those rules are disabled by the established
configuration and were not changed.

## After this phase's verified refactor

| Task | Baseline | Current |
|---|---:|---:|
| `:lwjgl3:detekt` | 4 | **0** (PASS) |
| `:android:detekt` | 0 | 0 |
| All other tasks | unchanged | unchanged |

The only production refactor was the cohesive responsibility extraction in
`StreamingDiagnosticLauncher` (see `refactoring-responsibility-map.md`). No numerical kernel was
modified. Raw machine-readable reports: `raw/detekt-baseline/`.
