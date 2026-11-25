# Phase 3A.2d qualification

## Scope

Research-only adaptive routing and boundary qualification. Production terrain generation and its defaults remain unchanged. The base regional grid remains 250 m; local 2×2 and 4×4 refinement overlays carry deterministic coordinates, source identities, separate outlets, imported connectors, and explicit coarse/fine transitions. The 125 m, 32 km, 20-seed, and 200-seed benchmarks were not run. Complex lake refinement remains out of scope.

## Completed checks

| Check | Result |
| --- | --- |
| Core test suite | 161 tests passed |
| Original regional qualification | 10/10 regions PASS |
| Regional balance exports | 10/10 PASS; maximum absolute residual about 2.21e-6 m³/year |
| Physical port ledger | 212/212 PASS |
| Source provenance | 91/91 records have measured source/flow fields, including local and imported contribution quantities |
| Original-region cross-boundary qualification | 34/34 PASS |
| Extended 14-transfer replay | 31 regional PASS, 8 explicit unsupported lake rows, 1 unsatisfied topology row |
| Extended replay generation-order determinism | 40/40 regional rows identical across normal, reverse, and deterministic randomized orders |
| Extended replay cross-boundary qualification | All 15 accepted neighboring pairs PASS; the remaining 4 pairs touch an unsupported lake case or the unresolved topology case |
| Extended replay connector geometry | 19/19 crossings PASS geometry checks |

The maximum conditioning among accepted extended replay rows is 91.69 m, within the 100 m limit. The maximum measured accepted port discrepancy is 2.39e-7 m³/year.

## Remaining blocker

Stage B does **not** pass. Seed `285101`, transfer `raster:22495:22321`, region `(12,16)` remains `UNSATISFIED_CONSTRAINTS`. Its 4× transit connector reaches child 2 with a valid stored geometry and downhill profile, but local source child 0 still resolves to child 2 instead of its authoritative outlet child 4. This would capture local runoff from parent 22496 (about 26,007.232 m³/year). The imported transfer is about 11,724,768.152 m³/year. The local flow must be represented as its own active adaptive route before this region can be accepted; the diagnostic result is not counted as a pass.

The two physical crossings around this region consequently remain unaccepted, even though their connector geometry is valid. Existing lake cases remain explicitly unsupported. Proceeding to Phase 3A.3 is not recommended until this lake-free source-routing conflict is resolved.

## Artifacts

- Ten-region qualification, ledgers, provenance, maps, and 34 crossing checks: `core/build/terrain-research/phase3a2d-ten-regions/`
- Focused Stage B replay: `core/build/terrain-research/phase3a2d-final/`
- Full 14-transfer Stage C/D replay: `core/build/terrain-research/phase3a2d-final/`

No production code, Docker containers, or unrelated project repositories were changed.
