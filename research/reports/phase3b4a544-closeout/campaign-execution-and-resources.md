# Campaign execution and resource ledger

Date: 2026-12-21. Host: macOS (x86_64), 8 physical cores, 16 GiB RAM, 64 GiB free
disk at start. Gradle 9.5.1, launcher JVM 24, Gradle daemon JVM 21 (from
`gradle-daemon-jvm.properties`). No performance claim is made; durations are
observations for resumability, not speedups.

## Executed campaigns

| Campaign | Mode | Sides | Command | Raw exits | Cases per side | Wall observation | Output size |
|---|---|---|---|---|---:|---|---|
| C1 `terrainHierarchyPhase3A2` | 250 m, 16 km, lake regions ON | `1790b30` / candidate | `--args="<out> 250 16000 24301,31693,229668,871107,285101 true"` | 0 / 0 | 5 | first reference run measured 120.12 s incl. Gradle; the qualified pair (`c1-ref2`/`c1-cand2`) was rerun after the plan; candidate not timed | 1.5 MB each |
| C2 `terrainRegionalPartitionQualification` | `qualification` (20 seeds x 16000/32000) | `1790b30` / candidate | `--args="<out> qualification"` | 0 / 0 | 40 | not captured for the first pair; rerun candidate in background | 52 MB each |
| C3 `terrainResearch` | source default `--count=200 --png=true` | `1790b30` / candidate | `-PresearchArgs="--count=200 --png=true --out=<out>"` | 0 / 0 | 200 | reference 141.31 s; candidate 94.40 s (second rerun) | 124-126 MB each |
| C4 `terrainFlowResearch` | `--full` | - | `-PresearchArgs="--full --out=<out>"` | not run | 4000 expected | blocked, see below | - |

All commands ran in isolated worktrees with task-owned output roots under
`~/Desktop/rpg_dev/phase3b4a544-closeout-work/runs/`; no side shared an output path
and no stale log was reused. Campaign plans were fixed before the qualified
candidate runs (`campaign-plans/`).

## C4: measured pilot and the actual blocker

Pilot on the reference: `--seeds=24301 --repeats=1` (2 terrain configurations,
4 routing configurations, 1 repeat). Wall 64.91 s including Gradle startup;
output 2.6 MB; 4 metrics rows. Extrapolating the measured work linearly to
`repeats=5` and 200 seeds gives roughly 10-14 hours per side - an estimate, not a
performance measurement.

The full campaign cannot run on this evidence set: `TerrainFlowResearch` requires
`core/build/terrain-research/noise-phase-2b/noise-baseline-compatibility.csv`
with a v6 baseline row per VALUE_PRODUCTION seed. The only populated retained copy
covers seeds 24301 and 285101; the 5.4.3 regeneration at `1790b30` produced a
header-only file because the historical v6 metrics CSV was unavailable, and the
current tree cannot reconstruct historical v6 values without inventing them.
Result: **BLOCKED on an external historical input**, plus a resource blocker even
if supplied. Exact continuation:
`./gradlew :core:terrainFlowResearch -PresearchArgs="--full --out=<task-owned>"`.
No resolution, seed count or repeat count was lowered.

## Resume

Completed output trees are retained under the run roots listed above. C1-C3 are
complete; C4 has only the bounded pilot and requires the missing baseline input
before any full run. No running process is counted as complete.
