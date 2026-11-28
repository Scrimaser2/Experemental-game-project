# Phase 3A.4a correctness audit (work in progress)

## Baseline and scope

The checked out baseline is `ed0cda2` (`Phase 3A.3: qualify regional lake refinement`). The Phase 3A.3 report and artifacts are retained under `phase3a3-lake-contract-progress.md` and ignored `core/build/terrain-research/phase3a3-final-qualification-20261127/`. The audit inventory is `phase3a4a-validation-inventory.csv`.

The Phase 3A.3 aggregate values report 17 authoritative-only logical lake ledgers, 80 graph-derived spillway reconstructions, bed correction up to 139.296 m, 403 lake boundary checks, 19 stitched masks, 40/40 original transfer rows, 142 auxiliary regions, and 1,870,360,576 bytes peak RSS.

A fresh baseline replay was completed into ignored `core/build/terrain-research/phase3a4a-baseline-replay-20261128/`. It produced 40/40 original transit rows PASS, 164/164 shoreline area checks within the rasterization tolerance, 403 boundary records (390 adjacent wet-mask matches and 13 no-adjacent-fragment records), 80 spillway source rows explicitly marked authoritative-only/unqualified (66 cascades, 14 spatial outlets), and 17 lake ledgers explicitly marked measurement-incomplete. The measured maxima were 95.371 m hydrological conditioning and 139.296 m bed correction. The 14-transfer runner does not re-run the auxiliary-region expansion, 19 stitched-mask matrix, or all staged Phase 3A.3 checks; prior report values remain historical evidence for those gates. The run took about 12 minutes and wrote roughly 0.8 GB of artifacts; stage-separated timing and peak RSS remain unavailable.

## Gate audit

`RegionalHydrologyContract` and `EffectiveHydrologyGraphV1` carry authoritative source, loss, transfer, lake, routing, elevation, and ownership constraints. Regional generation independently routes its local source allocation and records actual physical port quantities and a regional residual. This is meaningful regional physical evidence, but does not close each lake's upstream catchment.

The lake ledger at `TerrainHierarchyPhase3A2bReplay` calculates incoming and outgoing values from `graph.edges`, source and loss terms from `graph.sources` / `graph.losses`, and emits `AUTHORITATIVE_GRAPH_TERMS_ONLY_REGIONAL_MEASUREMENT_INCOMPLETE`. This is correctly incomplete.

The spillway reconstruction used the same authoritative incoming edges, precipitation and losses to derive the overflow, then exported the values in `measured_inflow_m3_y` / `reconstructed_outflow_m3_y` columns and used the derived amount as an outlet-region import. This is an authoritative consistency check, not a measurement. The code now labels these CSV columns as authoritative graph terms and assigns explicitly unqualified statuses to successful consistency rows; the derived quantity remains available as an expected routing constraint for replay.

Shoreline geometry is a deterministic cell-edge contour generated from a wet-cell mask. Fractional area accounting is measured from coverage weights, but the contour is not an independent intersection of terrain and authoritative water surface. Boundary checks compare adjacent wet masks and surfaces; they do not independently regenerate the neighbor constraint. Route hashes do not fingerprint every physical state component.

## Change in this work

`RegionalLakeBathymetryAuditor.auditCell` reports original, conditioned, candidate-bed, final-bed, surface, hydrological correction, additional bed correction, their combined displacement, and water depth. Water depth is kept separate from terrain modification. The unchanged 100 m combined threshold is enforced in the returned qualification boolean. Focused positive and negative tests cover a valid lake bed and a combined correction above 100 m.

This cell auditor is an executable contract primitive; it is not yet wired to every generated wet subcell because the current shoreline path does not retain the corresponding independently conditioned subcell elevation. Therefore no new complete `terrain-displacement-budget.csv` is claimed, and the Phase 3A.3 cases with bed corrections above 100 m remain unqualified.

The full core suite passed after the code changes: 204 tests, 0 failures, 0 errors, 0 skipped. `git diff --check` passed. The new bathymetry fixtures are among the 204 tests.

## Current verdict

**L1 physical qualification is incomplete.** The lake source closure, independent spillway flow, complete terrain displacement export, geometric shoreline intersection, shared-boundary constraint regeneration, and full-state fingerprint gates remain open. Historical PASS rows are not promoted by this audit. The added helper and relabeling make the known gaps more explicit, but do not meet the Phase 3A.4a definition of done or justify proceeding to Phase 3A.4b.
