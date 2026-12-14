# Static analysis finding inventory

Machine-readable inventory: `raw/detekt-baseline/finding-inventory.csv` (one row per distinct
finding: module, source set, file, line, column, rule, severity, message).

## Grouping

| Dimension | Distribution |
|---|---|
| Module | core 259 (main 92, research 167), research 18, rendering 7, lwjgl3 4 |
| Rule | CognitiveComplexMethod 95, CyclomaticComplexMethod 79, LongMethod 53, NestedBlockDepth 24, LongParameterList 16, LargeClass 11, SpreadOperator 5, TooManyFunctions 5 |
| Files | 44 |

## Top files by distinct findings (baseline)

| File | Findings |
|---|---:|
| `core/src/research/.../TerrainResearch.kt` | 49 |
| `core/src/research/.../TerrainPhase2FResearch.kt` | 48 |
| `core/src/research/.../TerrainHierarchyPhase3A2bReplay.kt` | 39 |
| `core/src/research/.../TerrainResolutionResearch.kt` | 32 |
| `core/src/research/.../TerrainFlowResearch.kt` | 30 |
| `core/src/main/.../generation/HydrologyResolver.kt` | 28 |
| `core/src/main/.../geography/RegionalLakeShoreline.kt` | 26 |
| `core/src/research/.../TerrainHierarchyPhase3A2.kt` | 20 |
| `core/src/research/.../TerrainTopologyAudit.kt` | 18 |
| `research/src/main/.../TerrainAtlasGenerator.kt` | 15 |

Line numbers move with edits; finding identity for comparison is
`module + sourceSet + file + rule + message subject`. Raw diagnostics are retained unchanged.

## Reconciliation with the historical baseline

The historical 267 report-level total is reproduced exactly. The per-source-set inventory adds 21
findings (`LongParameterList` 16, `SpreadOperator` 5) that the combined core Detekt run does not
report without type-resolution classpaths. They are retained as blockers, not discarded.
