# Bathymetry and terrain budget invariants

`RegionalLakeBathymetryReconciliation` owns the existing wet and dry fine-cell reconciliation loops. It does not choose a new shoreline or alter the wet-subcell selector.

For each wet subcell, hydrology displacement is measured from the original terrain to the conditioned terrain. The remaining bed budget is:

```text
availableBedBudget = max(0, configuredMaxConditioningM - abs(hydrologyCorrectionM))
```

The water-side target remains `waterSurfaceM - 0.01`. Only the minimum needed bed correction is applied, capped by the remaining shared budget. `RegionalLakeBathymetryAuditor` still validates the combined terrain displacement and wet-side condition.

For each dry subcell inside the authoritative parent support, the conditioned terrain is compared with the authoritative water surface. The existing no-op branch remains for terrain already above the surface with effectively zero hydrology correction. Otherwise, dry reconciliation raises terrain by at most the remaining common budget and records a dry-cell audit.

After both wet and dry edits, an independent connected terrain-threshold flood measurement runs over the reconciled sampled terrain. It remains separate from the fractional footprint coverage and selected wet-subcell weights.

No maximum displacement threshold is hard-coded by the extracted stage; it receives `RegionalTerrainConfig.maxConditioningM` (default 100 m). No flood algorithm, water level, fractional coverage, raster resolution, or tolerance was changed.

Focused synthetic orchestration evidence checks a wet cell with 50 m hydrology correction plus 40.01 m bed correction (90.01 m total), dry-cell audits, and the final independent flood measurement. Existing mathematical contract tests separately cover a budget overrun and dry-side validity. Full lake procedural field-by-field baseline equivalence remains subject to the characterization work listed in the phase matrix.
