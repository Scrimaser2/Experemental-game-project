# Static analysis before/after - Phase 3B.4a.5.3

Configuration: `docs/architecture/detekt.yml` unchanged (verified byte-identical to the 5.2
baseline config: Cyclomatic/Cognitive 15, LongMethod 50, LargeClass 300, LongParameterList 8/8,
NestedBlockDepth 4, TooManyFunctions 25/20). No threshold, rule activation, version
(2.0.0-alpha.3), baseline file, suppression annotation, ignore pattern or source-set change was
introduced at any checkpoint. `git diff` on the config is empty.

## Core main (this subphase's target)

| Task | Baseline `b16fdeb` | Final (this subphase) |
|---|---:|---:|
| `:core:detektMain` | 92 | **0** |
| `:core:detekt` aggregate main contribution | 82 | **0** |

Checkpoint progression (full-task runs): 92 (baseline) -> 89 (Biome) -> 70/69 after B ->
61 after C -> 45 raw / 44 true after D (one transient new finding split in-checkpoint; one
pre-existing G-lineage LongMethod +3 lines) -> 24 after E (one +1-line lineage growth in
`RegionalLakeShorelineOrchestration.construct` squeezed back) -> 5 after F -> **0 after G**.

Rule distribution of the 92 baseline findings (Appendix A of the task prompt, reproduced
exactly from the retained XML): CognitiveComplexMethod 30, CyclomaticComplexMethod 28,
LongMethod 18, LongParameterList 10, NestedBlockDepth 4, LargeClass 2. All 92 are resolved;
`finding-ledger.csv` carries one row per baseline finding with checkpoint and commit.

## Out-of-scope scopes (unchanged debt, measured at final qualification)

| Task | Baseline | Final (measured) |
|---|---:|---:|
| `:core:detektMain` | 92 | **0** |
| `:core:detektResearch` | 167 | 167 |
| `:core:detekt` aggregate (research part) | 156 | 156 |
| `:research:detekt` | 18 | 18 |
| `:rendering:detekt` | 7 | 7 |
| `:lwjgl3:detekt` | 0 | 0 |
| `:android:detekt` | 0 | 0 |
| Unique non-overlapping total | 284 | **192** |

Final XMLs are retained in `raw/final/detekt/` (plus the core SARIF). Identity diff vs
baseline: research/rendering exact; Core research has two lineage-preserved LongMethod
length shifts (`main` in `TerrainHierarchyPhase3A2.kt` 369->366,
`TerrainHierarchyPhase3A2bReplay.kt` 1220->1221) caused by the grouped call-site rewrites -
no new identities anywhere. No finding was "fixed" by moving code
to an unscanned source set: every new production file is in `core/src/main` and was scanned
by `:core:detektMain` (per-file checks during development plus full-task runs per checkpoint).

Per-file fast iteration used the identical Detekt CLI jar/classpath resolved from the Gradle
`detektMain` task (extracted via a task-classpath probe); every checkpoint was additionally
verified with the real Gradle task. No complexity values are invented: baseline metrics are
quoted from the retained XML messages; post-refactor compliance is "0 findings" under the
same thresholds (see `source-metrics.md` for LOC denominators).
