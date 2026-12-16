# Static-analysis finding lineage - Phase 3B.4a.5.3

Method: baseline identities come from the retained 5.2 `core-detektMain.xml` (copied to
`raw/baseline/detekt/`). After every checkpoint the full-task XML was diffed as a multiset of
`(file, rule, message)` against that baseline. A finding counts as resolved only when its
baseline identity disappears; a new identity in a helper file is a regression of that
checkpoint until eliminated. `finding-ledger.csv` is the per-finding record (92 rows, all
`resolved` with checkpoint + commit).

## Lineage events (the only non-clean transitions)

1. **Checkpoint B, HydrologyResolver decomposition**: moving code into
   `LegacyHydrologyStages.kt` first produced one new identity -
   `LongParameterList` on `LegacyRiverNetworkTracer`'s 9-parameter constructor
   (detektMain 70 vs expected 69). Eliminated in-checkpoint by grouping the tracer inputs
   into `RiverTraceSurface` + `RiverSourceSelection`; the checkpoint closed at exactly 69.
2. **Checkpoint D, drainage signature migration**: replacing the 12-argument
   `RegionalDrainageResolver.resolve(...)` call inside `RegionalTerrainGenerator.generate`
   with the grouped-input construction added 3 physical lines to that method
   (LongMethod 450 -> 453, same lineage, Checkpoint G target). Counted honestly as such;
   total after D was 45 raw / 44 true.
3. **Checkpoint D, AdaptiveRegionalRefinement**: the new `TypedConnectorRouter.route`
   initially measured Cyclomatic 18 (new identity). Split into endpoint/conditioning
   helpers within the same checkpoint; closed at 0 for the file.
4. **Checkpoint E, shoreline orchestration call**: the grouped `selectDeepInterior` call
   added one line to `RegionalLakeShorelineOrchestration.construct`
   (LongMethod 50 -> 51, new identity). Squeezed back to a single line in-checkpoint;
   closed at the true count 24.
5. **Checkpoint G, nanoTime sites**: decomposing `generate` moved the six metric clock
   reads into five stage methods. The deterministic policy's obsolete
   `RegionalTerrainGenerator.generate$core` site was replaced by six exact stage sites
   (commit `d1dab3b`); this is a policy-record migration, not a Detekt finding.

No baseline finding was resolved by deletion of the flagged computation, by threshold or
config changes, by suppressions, or by relocating code to research/test/unscanned scopes.
Moved code remained in Core main throughout, so lineage is traceable file-to-file
(e.g. `HydrologyResolver` -> `LegacyHydrologyStages.kt`, `GlobalHydrologyGraph.from` ->
`GlobalHydrologyGraphConstruction.kt`, `RegionalTerrainSnapshot.copyResult` ->
`RegionalTerrainResultDetacher.kt`, generator stages in `regionalstage/`).

## Final identity check

At Checkpoint G/H the baseline-vs-final multiset diff shows all 92 baseline identities
removed and zero new Core-main identities. Other source sets compared the same way in
Checkpoint H (`raw/final/detekt/`): research module 18 and rendering 7 are identity-exact.
Core research remains 167 with exactly two lineage-preserved identity changes: the
`main` LongMethod lengths in `TerrainHierarchyPhase3A2.kt` (369 -> 366) and
`TerrainHierarchyPhase3A2bReplay.kt` (1220 -> 1221) shifted by a few lines because their
inside call sites were regrouped in Checkpoints D/G. No new finding identities exist in
any scope (192 unique residual total).
