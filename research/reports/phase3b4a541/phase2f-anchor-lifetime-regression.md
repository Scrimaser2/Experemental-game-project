# AUD-54-01: Phase 2F anchor ownership and lifetime

## Confirmed source-level regression

At `1790b30` (`TerrainPhase2FResearch.kt`), the anchor pair was allocated **inside** each
`(seed, detailMode)` iteration, immediately before the resolution-pair loop:

```kotlin
for (seed in selected) for (detail in detailModes) {
    ...
    var sharedAnchors: Pair<Phase2FSpatial.Point, Phase2FSpatial.Point>? = null
    for ((a, b) in pairs) { ... val anchorPair = sharedAnchors ?: chooseAnchors(routeA.land).also { sharedAnchors = it } ... }
}
```

One selection served exactly the two pairs (`175→350`, `350→700`) of that seed/mode.

At `551c6b7` the state was hoisted into `main` (`val anchors = Phase2FAnchorState()`) and passed
through `runSeedLoop` into every `Phase2FPairContext`, so the first pair's anchors persisted
across all later seeds and detail modes.

## Correction

`TerrainPhase2FResearch.runSeedLoop` now creates a fresh `Phase2FAnchorState()` per
`(seed, detailMode)` before iterating the pairs; both pairs of that group share it. The
experiment-lifetime parameter was removed. `chooseAnchors`, grid/route formulas, traversability,
endpoint selection, seed ordering and RNG are unchanged.

## Reproduction evidence

| Observation | Evidence |
|---|---|
| Partial revision `551c6b7` crashes before writing artifacts: `OutOfMemoryError` in `Phase2FRoutes.appendCrossingCandidates` because `"$ctx.seed"` stringifies the whole `Phase2FPairContext` (worlds included) | `raw/logs/partial-phase2f.log` |
| Same stringification defect at 4 sites (`Phase2FComparison`, `Phase2FRoutes` ×2, `Phase2FSettlement`); fixed to `"${ctx.seed}"` | implementation commit `4c2e5df` |
| Reference anchor pairs (2 seeds × 2 modes, both pairs share one pair per group): 24301 → (77500,172500)-(347500,337500); 285101 → (257500,187500)-(332500,102500) | `raw/logs/ref-phase2f.log` + reference `traversal-comparison.csv` |
| Because 285101's anchors differ from 24301's, the old shared lifetime would have reused the first seed's pair for 285101 (incorrect scope), independent of the OOM | anchor values above |
| Corrected candidate vs reference `1790b30` on `--seeds=24301,285101`: all CSVs, manifest and report equivalent under the declared policy (only timing-derived lines volatile) | `raw/comparisons/cmp-phase2f.json`, `raw/logs/cand-phase2f.log` |
| `--report-from` and `--diagnostics-from` on identical task-owned copies: equivalent; original saved input tree unchanged (SHA-256 list before/after) | `raw/logs/ref-phase2f-reportfrom.log`, `raw/logs/cand-phase2f-diagfrom.log`, `raw/logs/ref-phase2f-before.sha256` |
| Owner-lifetime controls (shared lifetime collapses to 1 anchor pair; per-group ownership keeps 4 distinct groups and shares within each group) | `Phase2FAnchorLifetimeTest` |

## Retained-bad-implementation negative control

`551c6b7` cannot run as-is (OOM). In the task-owned partial worktree only the four
`"$ctx.seed"` sites were corrected (no anchor change) and a debug probe printed the anchor
state identity and chosen pair per pair context. Actual observed output
(`raw/logs/bad-phase2f-probe.log`):

```
ANCHOR_PROBE seed=24301 ... stateId=1256728724 chosen=77500.0,172500.0   (all 4 groups)
ANCHOR_PROBE seed=285101 ... stateId=1256728724 chosen=77500.0,172500.0  (all 4 groups)
```

One state object for every `(seed, detail mode)` group, and seed 285101 reuses seed 24301's
anchors. The independent reference selects `(257500,187500)-(332500,102500)` for 285101.
The corrected candidate selects each seed's own pair (see above), proving the scope leak and
its repair. A probe run is instrumentation of the retained bad implementation, not a
scientific baseline.

No precise scientific impact is claimed beyond the rows that would have reused another
seed's anchors.

## Gate

- Both resolution pairs per seed/mode compared: yes (traversal rows for R175–R350 and R350–R700).
- Both detail modes: yes.
- No new Detekt finding in Phase 2F files (final `:core:detektResearch` = 20, all in the unchanged Replay file).
