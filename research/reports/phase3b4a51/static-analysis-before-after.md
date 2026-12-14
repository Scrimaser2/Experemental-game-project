# Static analysis before / after (Detekt)

No Detekt configuration, threshold, source-set coverage, version, baseline or
suppression was changed (no baseline files exist in the modules; verified).
Before-state: Phase 3B.4a.5 final reports at production-identical source
(`2842ecd..a0a2b89` production-empty diff). After-state: candidate `b13a292`,
raw XML in `raw/final/detekt/`.

| Task | Before | After |
|---|---:|---:|
| `:core:detektMain` | 92 | 92 |
| `:core:detektResearch` | 167 | 167 |
| `:core:detekt` (aggregate) | 238 | 238 |
| `:research:detekt` | 18 | 18 |
| `:rendering:detekt` | 7 | 7 |
| `:lwjgl3:detekt` | 0 | 0 |
| `:android:detekt` | 0 | 0 |

Identity analysis (rule + normalized file + message; moved files mapped
`geography/X.kt → geography/regionalstage/X.kt`, orchestrator findings split by
original line ≥143 / adaptive object ≥168): **0 added, 0 removed** in every Core
scope — every finding in the moved bodies is the same finding at its new
location (a relocated finding is not counted as fixed). The lwjgl3
Phase 3B.4a.5 *baseline* XML (4 findings) predates that phase's extraction; the
valid before-count is the final 0, matching after.

## Aggregate overlap (the 21-instance difference, explained by identity)

Core main (92) and Core research (167) finding identities are **disjoint**
(intersection 0). Their union is 259 distinct instances. The aggregate
`:core:detekt` report (238) is a strict subset of that union: the 21 instances
present in the per-source-set reports but absent from the aggregate are exactly
16 × `LongParameterList` and 5 × `SpreadOperator` (the aggregate task applies a
different effective rule set for these two rules). Therefore:

- Report-level sum (aggregate-based): 238 + 18 + 7 + 0 + 0 = **263** — a sum of
  report totals, not a unique-defect count.
- Globally unique identities across all scopes (deduplicated by
  rule+file+message): 259 (core union) + 18 (research) + 7 (rendering) = **284**.
  The aggregate report must not be added to main/research (subset overlap).

## Root check

`./gradlew check --continue` executed (exit 1) with exactly three failures, all
inherited Detekt aggregates: `:core:detekt` (238), `:research:detekt` (18),
`:rendering:detekt` (7). All architecture/headless/test tasks in the graph
executed; the logical-dependency, spatial, deterministic-kernel and headless
gates pass inside it. Log: `raw/final/logs/root-check.log`. This matches the
preceding phase's root-check attribution; no new failure was introduced, and
nothing was disabled or weakened to achieve non-regression.
