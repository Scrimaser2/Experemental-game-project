# Phase 3A.4a correctness audit

## Baseline and execution

Phase 3A.3 baseline report and artifacts remain preserved; baseline commit `ed0cda2`. The Phase 3A.4a gap-audit commit is `644c6dc`. Final implementation source was run from that revision plus the dirty worktree fingerprint recorded in `core/build/terrain-research/phase3a4a-qualification-replay-20261128/qualification-checkpoints.csv`.

The final catchment-closure replay completed the selected 14-transfer, 40-row corpus and expanded recursive lake dependencies to include upstream lake fragment owners and their catchment/source and inlet/outlet route regions. The output is under ignored `core/build/terrain-research/phase3a4a-qualification-replay-20261128/`. The final 14/14 checkpoint set records source revision `d20d3b3` and final dirty-worktree fingerprint `2916c3c5179092537a4e9f5f65170c7ac94e07fc76d9854f7bd4a2e4f684dd23`. The manifest still says `RERUN_REQUIRED_CHECKPOINT_NOT_RESTARTABLE`; it does not serialize enough completed per-transfer state for safe continuation.

The full core suite passed **212/212 tests**, with 0 failed, 0 errors, and 0 skipped. `git diff --check` passed. The tests include negative and positive bathymetry budgets, terrain-threshold flood connectivity, shared physical boundary intervals, missing outlet discharge, upstream cascade accounting, fractional coverage/bed/source fingerprint perturbations, and a 20,000-edge streamed graph identity fixture.

After the measurement-scope correction, the full core suite passed again: **212/212**, 0 failed, 0 errors, 0 skipped. The full 14-transfer replay was repeated from the corrected source and its 14/14 completion records and final CSVs were regenerated.

## Correctness and architecture changes

- `RegionalLakeBathymetryAuditor` records original, conditioned, candidate/final bed, authoritative surface, hydrology correction, bed correction, total displacement, and water depth. The original 100 m terrain limit is shared across hydrology and bed changes; water depth is not counted as terrain movement. Cells that meet the displacement cap but lack positive valid depth stay unqualified.
- Lake shoreline generation now measures connected raw terrain subcells below the authoritative surface. Shared-boundary validation compares those independently measured wet intervals. The terrain flood is seeded by the allocated wet mask; it independently checks terrain occupancy/area conditional on those seeds, and does not independently search the whole world for a new footprint.
- Logical lake balances distinguish expected graph quantities from routed terrestrial runoff, actual regional ports, inventory-derived lake precipitation/losses, measured upstream lake discharge, and measured regional spillway/cascade discharge. Lake outflow remains unqualified without a resolved regional outlet edge and discharge. Generated dependency regions with non-PASS status also invalidate closure.
- Per-lake measurement scope includes all physical lake fragment owners, incoming and outgoing authoritative route regions, recursive upstream and downstream lake dependencies, and contributing catchment/source owners. Measured local runoff, port inflows, outlet discharge, and outlet-edge resolution are restricted to that declared closure; another generated region cannot supply a measurement from outside the lake's scope. Fragment-owner detection uses exact positive-area parent-square intersection with region bounds, avoiding full regional rasterization for scope discovery.
- Full regional state SHA-256 includes source/runoff, terrain arrays, routing/ports, adaptive connectors, lake ownership/coverage, shoreline geometry, bathymetry audit, graph, and ledger terms. Hashes match across 571 regional records under reverse, randomized, and isolated generation; all 1,713 whole-state comparisons reported no difference. Component-by-component hash differences are not exported.
- Alternative order runs stream one regional result at a time. Graph identity hashes canonical node/edge/source records incrementally, avoiding one large canonical graph string. This removed the observed `StringBuilder` heap exhaustion while retaining canonical record order.

## Final replay measurements

The original transit rows remain distinct: **34/40 PASS**, **6 `UNSUPPORTED_LAKE_SHORELINE`**. They are not removed or reclassified. Across the expanded generated dependency closure, 531 auxiliary region records were **293 PASS**, **209 `UNSUPPORTED_LAKE_SHORELINE`**, and **29 `UNSATISFIED_CONSTRAINTS`**. The per-transfer dependency metrics sum to 555 required-region references, 555 unique region references, and 3,426 regional generation instances across order checks.

All **69/69** emitted independent lake ledger records remain incomplete after recursive closure and fail-closed generated-region status checks. The spillway measurement export has 1,190 records: **972 incomplete scopes** and **218 unavailable independent measurements**. No full-corpus lake balance passed. Transfer identity has 69 records: **48 canonical identities**, **21 missing canonical cascade representations**. The cascade export has **21 independently unqualified** and **21 missing canonical cascade** records.

The expanded regional water ledger records a maximum absolute residual of **244,331,065.01 m³/year**, at seed `229668`, transfer `raster:22567:22393`, region `13,18`. That auxiliary region is `UNSATISFIED_CONSTRAINTS`, with 203.621 m shared-boundary conditioning and a lake 132 wet-terrain-above-surface conflict. This is a failing measurement, not a conservation pass. Maximum transit port discrepancy among original rows remains `4.76837158203125e-7 m³/year`.

The bathymetry export contains **6,480,008 subcell records**. Maximum total terrain displacement and additional bed correction remain bounded at **100 m**, the unchanged cap. **3,603 cells** remain `UNQUALIFIED_BUDGET_OR_DEPTH`. The cap does not make the affected lake geometry/depth valid.

There are **460 regional shoreline records**: 195 fractional rasterization-area PASS, 213 unqualified by the terrain geometry gate, 45 with wet terrain above surface, and 7 generation failures. Lake 114 at seed 229668 / transfer `raster:22567:22393` retains a terrain-threshold area discrepancy of **198,934,671.34 m²** against a **6,226,465.89 m²** bound. The 850 shared-boundary records contain 308 terrain-threshold edge PASS, 482 failed or unmeasured edges, and 60 without a generated neighbor. The terrain-threshold stitched masks pass **9/19**, leaving 10 unqualified. All 26 shared-boundary constraint re-derivations matched bitwise.

The five effective authoritative graph audits were valid. This does not qualify the regional stitched graph: lake transfer identities, dependency balances, shorelines, and regional failures remain as reported above. The regenerated 5,943-row `failure-inventory.csv` includes transit, lake, shoreline, bathymetry, boundary, cascade, spillway, auxiliary region, and regional residual findings emitted by the final exporter. It includes 3,603 budget/depth cases, 1,041 incomplete-scope records, and 482 failed/unmeasured shared edges.

## Artifacts and performance

Machine-readable output includes validation inventory; transit replay; regional and generated-scope stitched ledgers; independent lake balance, completeness, dependency closure, and source contribution; transfer identity and cascade accounting; spillway measurement; bathymetry and total displacement; shoreline geometry and segments; boundary intersections; state fingerprints and determinism comparisons; performance/dependency metrics; checkpoints; and a consolidated failure inventory. PNG layers show original and conditioned terrain, lake beds/corrections, authoritative and refined footprints, effective flow, and spillway/inflow routes. Visuals are diagnostic, not acceptance evidence. Dependency graph visualizations are not included.

The latest instrumented phase totals were 90.25 seconds for world/graph/partition contract construction, 1,652.23 seconds accumulated regional generation calls, and 6.89 seconds artifact rendering; lake-closure work is embedded in regional/replay stages. Sampled used heap reached about 1.88 GB. Peak process RSS was not measured. Routing, adaptive routing, conditioning, footprint allocation, bathymetry, shoreline, geometry validation, fingerprinting, and serialization do not have separate phase timers. There is no cold/warm cache experiment. Phase 3A.3 reported 583.039 ms mean Stage C generation versus 121.162 ms in Phase 3A.2d, 984.71 seconds full replay/export, and 1,870,360,576 bytes peak RSS. The final 3A.4a runtime includes expanded catchment regions and repeated order checks, so it is not a like-for-like Stage C performance comparison.

## Final verdict and blockers

**L1 physical qualification is incomplete. Do not proceed to Phase 3A.4b.** Mandatory acceptance criteria remain unsatisfied:

1. All 69 emitted logical lake balances are incomplete; contributing regions include external boundaries or generated failures. Actual outlet flow/connectivity is unavailable for the affected records.
2. The selected replay includes 6 failed original transit rows, 29 unsatisfied auxiliary regions, and 209 unsupported auxiliary shorelines.
3. Terrain-threshold area, stitched masks, shared boundary intersections, and 3,603 bathymetry/depth cells fail or remain unqualified.
4. A regional conservation record has a 244.33 million m³/year residual and an unsatisfied route/shoreline contract.
5. The runner writes atomic completion manifests but cannot safely resume. Performance stage instrumentation and dependency graph visuals remain incomplete.
6. The full original ten-region/nine-chain regression stage and every historical Stage C fixture matrix were not rerun in this final catchment corpus. Their prior results remain historical evidence only.

Preserve the affected scenarios as unqualified. Production generation defaults, gameplay behavior, and global hydrology design remain unchanged. The audited implementation is committed as `20dde8e` (`phase3a4a: close recursive lake measurement scope`), `d20d3b3` (`phase3a4a: include all qualification failures in inventory`), `6355bda` (`phase3a4a: qualify physical lake gates and closure`), and `644c6dc` (`phase3a4a: make lake qualification gaps explicit`).
