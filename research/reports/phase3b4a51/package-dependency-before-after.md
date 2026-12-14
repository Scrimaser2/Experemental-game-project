# Package dependency graph: before / after (measured)

Extraction: `jdeps --multi-release base -verbose:class -filter:none` over every
compiled Core main class file (617 classes in both states), runtime classpath from
`:core` main. Counts are distinct class-reference pairs, not call counts. Raw data:
`raw/baseline/jdeps-core-main.txt`,
`raw/baseline/analyzer/package-graph.json` (baseline, reproduced independently),
`raw/after/analyzer/package-graph.json` and `raw/after/analyzer/class-edges.csv`.
The baseline reproduction matches the Phase 3B.4a.5 measurement exactly (617
classes, 8 packages, 13 edges, 74/317); there are no count differences to explain.

## Exact package graph

| From (`com.dungeonMaster.`) | To | Before | After |
|---|---|---:|---:|
| `geography` | `generation` | 69 | 61 |
| `geography` | `geography.regionalstage` | 74 | **0** |
| `geography.regionalstage` | `generation` | 4 | 12 |
| `geography.regionalstage` | `geography` | 317 | 415 |
| `runtime.streaming` | `spatial` | 65 | 65 |
| `runtime.terrain` | `generation` | 9 | 9 |
| `runtime.terrain` | `geography` | 17 | 16 |
| `runtime.terrain` | `geography.regionalstage` | 0 | 1 |
| `runtime.terrain` | `spatial` | 3 | 3 |
| `spatial` | `geography` | 57 | 57 |
| `terrain` | `generation` | 1 | 1 |
| `terrain` | `geography` | 2 | 2 |
| `terrain` | `spatial` | 22 | 22 |
| `terrainresearch` | `generation` | 1 | 1 |

## SCCs

- Before: one nontrivial SCC `{geography, geography.regionalstage}`.
  Cycle (real class edges, representative): `geography.AdaptiveRegionalRefinement
  -> regionalstage.ConflictAwareRegionalRouter`,
  `regionalstage.AdaptiveCandidateRoute -> geography.AdaptiveFlowPath`.
- After: **no nontrivial SCC** in the full Core production graph. The graph is a
  DAG: `regionalstage -> geography -> generation`, `spatial -> geography`,
  `terrain -> {spatial, geography, generation}`,
  `runtime.terrain -> {regionalstage, geography, spatial, generation}`,
  `runtime.streaming -> spatial`, `terrainresearch -> generation`.

## Logical graph

Logical nodes (exact package unless overridden):
`generation`, `geography` (contracts/kernels + global hydrology),
`regional.stage`, `regional.orchestration` (the `RegionalTerrainGenerator` class
and its nested classes, prefix override), `spatial`, `terrain`,
`runtime.streaming`, `runtime.terrain`, `terrainresearch`.
After-state logical edges include `regional.orchestration -> regional.stage`,
`regional.orchestration -> geography`, `regional.stage -> geography`,
`regional.stage -> generation`, `geography -> generation`,
`runtime.terrain -> regional.orchestration`. Forbidden directions (policy):
`generation -/-> geography/regional.*`, `geography -/-> regional.stage/
regional.orchestration`, `regional.stage -/-> regional.orchestration`,
lower packages (`spatial`, `terrain`, `runtime.streaming`) `-X-> regional.*`.
See `logical-package-policy.md`.

## Scope limitations

The mandatory graph scope is compiled **Core main** production classes. Other
module package graphs (rendering, lwjgl3, android, research module) are not
claimed acyclic by this gate; the pre-existing renderer-scoped
`:lwjgl3:terrainRendererArchitectureCheck` (with its own cycle fixture) is
preserved unchanged. Gradle module direction remains enforced by
`architectureCheck` (ARCH-019). ARCH-001 therefore stays PARTIAL repository-wide
with a scoped Core-production PASS (see qualification matrix).
