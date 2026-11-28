# Phase 3A.4a correctness audit

## Baseline and execution

Phase 3A.3 baseline report and artifacts remain preserved; baseline commit `ed0cda2`. The Phase 3A.4a gap-audit commit is `644c6dc`. Final implementation source was run from that revision plus the dirty worktree fingerprint recorded in `core/build/terrain-research/phase3a4a-qualification-replay-20261128/qualification-checkpoints.csv`.

The final catchment-closure replay completed the selected 14-transfer, 40-row corpus, then generated the physical source-owner regions and incoming/outgoing route regions needed by selected lake scopes. The output is under ignored `core/build/terrain-research/phase3a4a-qualification-replay-20261128/`. It contains 14 atomic transfer completion entries, but the checkpoint manifest explicitly says `RERUN_REQUIRED_CHECKPOINT_NOT_RESTARTABLE` because it does not serialize enough completed per-transfer state for safe continuation.

The full core suite passed **212/212 tests**, with 0 failed, 0 errors, and 0 skipped. `git diff --check` passed. The tests include negative and positive bathymetry budgets, terrain-threshold flood connectivity, shared physical boundary intervals, missing outlet discharge, upstream cascade accounting, fractional coverage/bed/source fingerprint perturbations, and a 20,000-edge streamed graph identity fixture.

## Correctness and architecture changes

- `RegionalLakeBathymetryAuditor` records original, conditioned, candidate/final bed, authoritative surface, hydrology correction, bed correction, total displacement, and water depth. The original 100 m terrain limit is shared across hydrology and bed changes; water depth is not counted as terrain movement. Cells that meet the displacement cap but lack positive valid depth stay unqualified.
- Lake shoreline generation now measures connected raw terrain subcells below the authoritative surface. Shared-boundary validation compares those independently measured wet intervals. The terrain flood is seeded by the allocated wet mask; it independently checks terrain occupancy/area conditional on those seeds, and does not independently search the whole world for a new footprint.
- Logical lake balances distinguish expected graph quantities from routed terrestrial runoff, actual regional ports, inventory-derived lake precipitation/losses, measured upstream lake discharge, and measured regional spillway/cascade discharge. Lake outflow remains unqualified without a resolved regional outlet edge and discharge. Generated dependency regions with non-PASS status also invalidate closure.
- Full regional state SHA-256 includes source/runoff, terrain arrays, routing/ports, adaptive connectors, lake ownership/coverage, shoreline geometry, bathymetry audit, graph, and ledger terms. Hashes match across 392 regional records under reverse, randomized, and isolated generation; all 1,176 whole-state comparisons reported no difference. Component-by-component hash differences are not exported.
- Alternative order runs stream one regional result at a time. Graph identity hashes canonical node/edge/source records incrementally, avoiding one large canonical graph string. This removed the observed `StringBuilder` heap exhaustion while retaining canonical record order.

## Final replay measurements

The original transit rows remain distinct: **34/40 PASS**, **6 `UNSUPPORTED_LAKE_SHORELINE`**. They are not removed or reclassified. Across the generated dependency closure, 352 auxiliary region records were **205 PASS**, **130 `UNSUPPORTED_LAKE_SHORELINE`**, and **17 `UNSATISFIED_CONSTRAINTS`**. The dependency metrics aggregate 544 required-region references, 365 unique generated dependency regions, and 2,352 regional generation instances across order checks.

All **47/47** emitted independent lake ledger records are incomplete after the final fail-closed check of generated dependency-region status. The spillway measurement export has 714 records: **632 incomplete scopes** and **82 unavailable independent measurements**. No full-corpus lake balance passed. Transfer identity has 47 records: **36 canonical identities**, **11 missing canonical cascade representations**. The cascade export has **17 independently unqualified** and **11 missing canonical cascade** records.

The regional water ledger records a maximum absolute residual of **49,342,678.90 m³/year**, at seed `229668`, transfer `raster:22567:22393`, region `13,13`. That region is `UNSATISFIED_CONSTRAINTS`; the message reports an invalid parent catchment anchor map and lake 104 shoreline discrepancy. This is a failing measurement, not a conservation pass. Maximum transit port discrepancy among exported original rows was `4.76837158203125e-7 m³/year`; maximum hydrological conditioning was `95.371389 m`.

The bathymetry export contains **4,640,295 subcell records**. Maximum total terrain displacement and additional bed correction are both **100 m**, at the unchanged cap. **1,779 cells** remain `UNQUALIFIED_BUDGET_OR_DEPTH`; maximum hydrological correction was `76.289736 m`. The 100 m cap does not make the affected lake geometry/depth valid.

There are **274 regional shoreline records**: 115 fractional rasterization-area PASS, 119 unqualified by the terrain geometry gate, 33 with wet terrain above surface, and 7 generation failures. Lake 114 at seed 229668 / transfer `raster:22567:22393` has a terrain-threshold area discrepancy of **198,934,671.34 m²** against a **6,226,465.89 m²** bound. The 529 shared-boundary records contain 248 terrain-threshold edge PASS, 228 failed or unmeasured edges, and 53 without a generated neighbor. The terrain-threshold stitched masks pass **9/19**, leaving 10 unqualified. All 26 shared-boundary constraint re-derivations matched bitwise.

The five effective authoritative graph audits were valid. This does not qualify the regional stitched graph: lake transfer identities, dependency balances, shorelines, and regional failures remain as reported above. The 3,187-row `failure-inventory.csv` aggregates transit, lake, shoreline, bathymetry, boundary, cascade, spillway, auxiliary region, and regional residual findings from the final export tables.

## Artifacts and performance

Machine-readable output includes validation inventory; transit replay; regional and generated-scope stitched ledgers; independent lake balance, completeness, dependency closure, and source contribution; transfer identity and cascade accounting; spillway measurement; bathymetry and total displacement; shoreline geometry and segments; boundary intersections; state fingerprints and determinism comparisons; performance/dependency metrics; checkpoints; and a consolidated failure inventory. PNG layers show original and conditioned terrain, lake beds/corrections, authoritative and refined footprints, effective flow, and spillway/inflow routes. Visuals are diagnostic, not acceptance evidence. Dependency graph visualizations are not included.

The instrumented phase totals were 88.86 seconds for world/graph/partition contract construction, 1,103.17 seconds accumulated regional generation calls, 5.61 seconds independent lake closure work, and 5.92 seconds artifact rendering. The final wall run was about 29 minutes; sampled used heap reached about 1.56 GB. Peak process RSS was not measured. Routing, adaptive routing, conditioning, footprint allocation, bathymetry, shoreline, geometry validation, fingerprinting, and serialization do not have separate phase timers. There is no cold/warm cache experiment. Phase 3A.3 reported 583.039 ms mean Stage C generation versus 121.162 ms in Phase 3A.2d, 984.71 seconds full replay/export, and 1,870,360,576 bytes peak RSS. The final 3A.4a runtime includes expanded catchment regions and repeated order checks, so it is not a like-for-like Stage C performance comparison.

## Final verdict and blockers

**L1 physical qualification is incomplete. Do not proceed to Phase 3A.4b.** Mandatory acceptance criteria remain unsatisfied:

1. All 47 emitted logical lake balances are incomplete; contributing regions include external boundaries or generated failures. Actual outlet flow/connectivity is unavailable for the affected records.
2. The selected replay includes 6 failed original transit rows, 17 unsatisfied auxiliary regions, and 130 unsupported auxiliary shorelines.
3. Terrain-threshold area, stitched masks, shared boundary intersections, and 1,779 bathymetry/depth cells fail or remain unqualified.
4. A regional conservation record has a 49.34 million m³/year residual and an unsatisfied route/shoreline contract.
5. The runner writes atomic completion manifests but cannot safely resume. Performance stage instrumentation and dependency graph visuals remain incomplete.
6. The full original ten-region/nine-chain regression stage and every historical Stage C fixture matrix were not rerun in this final catchment corpus. Their prior results remain historical evidence only.

Preserve the affected scenarios as unqualified. Production generation defaults, gameplay behavior, and global hydrology design remain unchanged. The audited implementation and fixtures are committed as `6355bda` (`phase3a4a: qualify physical lake gates and closure`), on top of `644c6dc` (`phase3a4a: make lake qualification gaps explicit`).
