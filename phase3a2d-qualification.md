# Phase 3A.2d qualification

## Scope

Research-only adaptive routing and cross-region qualification. Production terrain generation and defaults remain unchanged. The base regional grid remains 250 m; local 2×2 and 4×4 refinement overlays retain deterministic coordinates, source identities, connector IDs, and explicit coarse/fine transitions. The 125 m, 32 km, 20-seed, and 200-seed benchmarks were not run. Complex lake refinement remains out of scope.

## Resolution of the seed 285101 topology conflict

The first mismatch was a dry child cell whose expected terminal label followed a coarse catchment even though its resolved path joined the transit-only outlet. The five local physical sources `22496`, `22671`, `22846`, `23021`, and `23196` retained their authoritative child-4 outlet. The actual active child-64 runoff from parent `22496` also resolves to child 4.

The generator now pins a typed imported connector to its own coarse terminal before the regional solve, provided that cell has no local runoff owner. It reconciles dry zero-flow child destinations only when local runoff, imported flow, and accumulation are all below tolerance, and never rewrites a source or port cell. That allows the local 250 m paths to drain to child 4 while the separate 4× transit connector drains to child 2. The transferred volume is injected once. A bounded 4× local-source route remains available as a fallback if an active source path still conflicts.

Focused Stage B result for seed `285101`, transfer `raster:22495:22321`, region `(12,16)`: **PASS**. Regional residual is `1.79e-7 m³/year`; selected conditioning is `95.37 m`, within the 100 m limit. The transit connector has 11 refined vertices and ends at child 2. Local source cells and parent anchors retain child 4. The two physical boundary profiles both pass.

## Qualification results

| Check | Result |
| --- | --- |
| Core test suite | 164 tests passed |
| Original regional qualification | 10/10 regions PASS |
| Regional water ledger | 10/10 PASS; maximum absolute residual `2.21e-6 m³/year` |
| Spatial port ledger | 212/212 PASS |
| Source provenance | 91/91 records measured with local/imported contribution quantities, resolved destination, and actual flow |
| Original-region cross-boundary checks | 34/34 PASS |
| Extended 14-transfer replay | 32 regional PASS, 8 explicit unsupported lake rows, 0 topology failures |
| Extended replay determinism | 40/40 regional rows identical in normal, reversed, and randomized generation orders |
| Extended cross-boundary checks | 17/17 accepted neighboring pairs PASS; two lake-touching pairs remain unsupported |
| Extended connector geometry | 19/19 crossings PASS geometry checks |

The maximum conditioning among accepted extended replay rows is `95.37 m`. The maximum accepted port-flow discrepancy is below `2.4e-7 m³/year`.

## Recommendation

The lake-free Phase 3A.2d acceptance cases now pass. Proceed to **Phase 3A.3: Regional Lake and Shoreline Refinement**, keeping the eight existing lake rows explicitly unsupported until that work is implemented.

## Artifacts

- Ten-region qualification, ledgers, provenance, maps, and 34 crossing checks: `core/build/terrain-research/phase3a2d-postfix-ten-regions/`
- Focused Stage B: `core/build/terrain-research/phase3a2d-local-route/`
- Full 14-transfer Stage C/D replay and exact local-source route exports: `core/build/terrain-research/phase3a2d-postfix/`
