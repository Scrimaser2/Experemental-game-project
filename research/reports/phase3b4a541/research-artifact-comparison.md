# Research artifact comparison

Reference: `1790b30` (independent pre-5.4 worktree). Candidate: this continuation.
All comparisons use `tools/research/compare_artifacts.py` with predeclared policies; raw
results are in `raw/comparisons/`.

| Runner / mode | Seeds / bounded options | Verdict | Raw result |
|---|---|---|---|
| terrainResearch, PNG on | 24301,285101,229668 | EQUIVALENT | `cmp-terrain.json` |
| terrainResearch, PNG off | same | EQUIVALENT | `cmp-terrain-nopng.json`, `cmp-terrain2.json` |
| terrainResearch, practical effects | `--min-effect-length_m=1.0 --min-effect-route_sinuosity=0.01` | EQUIVALENT | `cmp-terrain-eff.json` |
| terrainPhase2FResearch | 2 seeds × 2 detail modes × both resolution pairs | EQUIVALENT | `cmp-phase2f.json` |
| Phase 2F `--report-from` / `--diagnostics-from` | identical task-owned copies | EQUIVALENT | `cmp-phase2f-reportcopy.json` |
| terrainNoiseResearch (pilot) | 24301,285101 | EQUIVALENT | `cmp-noise.json` |
| terrainResolutionResearch | 2 seeds, 175+350, PNG off | EQUIVALENT | `cmp-resolution.json` |
| terrainTopologyAudit | reference 2D output as source | EQUIVALENT | `cmp-topology.json` |
| terrainHierarchyPhase3A | fixed pilot seeds (5) | EQUIVALENT | `cmp-h3a.json` |
| terrainHierarchyPhase3A1 | fixed pilot seeds | EQUIVALENT | `cmp-h3a1.json` |
| terrainHierarchyPhase3A1bImplementation | fixed pilot seeds | EQUIVALENT | `cmp-h3a1b.json` |
| terrainHierarchyPhase3A2 | 2 seeds, 250 m, 16 km, lake regions off | EQUIVALENT | `cmp-h3a2.json` |
| terrainPhase3A4aOriginalStageCReplay | original five seed pairs | EQUIVALENT | `cmp-stagec.json` |
| terrainRegionalPartitionQualification | `seed=24301` | EQUIVALENT | `cmp-rpq.json` |
| terrainFlowResearch (FLOW_ONLY, D8+DINF) | 2 seeds, repeats=1, authentic generated Phase 2B seeds | EQUIVALENT | `cmp-flow.json`, `cmp-flow2.json` |
| terrainFlowPerformanceResearch | seed 24301 | EQUIVALENT | `cmp-flowperf.json` |
| terrainFlowScalingResearch | all source sizes (175/350/700) | EQUIVALENT | `cmp-flowscaling.json` |
| terrainPhase3A4bRuntimeBenchmark | qualified-lake-free + known-unsatisfied, both modes, 1 sample | EQUIVALENT | `cmp-bench.json` |

## First divergences found and how they were handled

1. `terrainHierarchyPhase3A`: candidate lacked `README.md` (a real regression from the 5.4
   extraction). Restored in source (AUD-541-02); post-fix comparison EQUIVALENT.
2. `terrainPhase2FResearch` on `551c6b7`: `OutOfMemoryError` from `"$ctx.seed"` (whole context
   stringified). Fixed in 4 sites; the corrected run is equivalent to the reference.
3. Policy refinements were limited to values the source defines as runtime telemetry
   (timings, allocations, heap/GC/RSS, PIDs, JVM timestamps, revision metadata); each is an
   explicit numeric volatile column or a narrow line regex, never a whole section.

## Notes

- `terrainResolutionResearch` with PNG enabled fails on a missing input image in both
  revisions (inherited behavior); the bounded run used `--png=false`.
- Timing-only differences remain expected and are not treated as scientific drift.
