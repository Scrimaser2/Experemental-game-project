# Phase 3B.4a.4.1c.1 acceptance

## Functional lake contracts

| Criterion | Status | Evidence |
|---|---|---|
| LK01 actual preparation fast path | PASS | Direct stage call, empty overlay and zero sampler invocations |
| LK02 fractional footprint preparation | PASS | Direct clipping, fraction, parent identity/owner, conservation and refiner output |
| LK03 authoritative surface and shoreline grid | PASS | Direct surface, dimensions, refinement, cell size, coordinates and sampled values |
| LK04–LK12, LK14, LK18–LK20 | PASS | Reused prior direct evidence; current source tests also ran in full suite |
| LK13 invalid/non-finite/negative overflow | PASS | Coordinator-driven numeric boundaries, diagnostics and mutation assertions |
| LK15 incompatible source ownership | PASS | Balanced local outlet conflict and compatible control |
| LK16 conditional additional drainage count | PASS | Exact counts across all nine required scenarios; resolver forwards production state |
| LK17 multi-lake partial mutation/order | PASS | Sorted processing, failure overwrite, later processing, shared outlet and retained mutation |
| LK21 independent area qualification | PASS | Actual qualifier, rasterizer and flood measurement at/within/beyond existing boundaries |
| LK22–LK26 bathymetry | PASS | Prior direct evidence plus negative correction, exact shared budget, dry failure and threshold tests |
| LK27 integrated canonical lake graph | PASS | Actual integration output, identity/direction/volume/fallback/threshold and issue order |
| LK28 graph validator failures | PASS | Reused prior direct contract evidence; current suite ran |
| LK29 ordered qualification diagnostics | PASS | Exact first-failure assertions across surface, geometry, flooding and audit cases |
| LK30 adjacent/partial-edge geometry | PASS (bounded synthetic orchestration) | Actual preparation and shoreline components; no procedural full-world edge claim |
| LK31 request order and cache mode | PASS (bounded corpus) | Independent fresh contexts, forward/reverse/shuffle; all RG01–RG07 in both modes |
| LK32 retained snapshot stability | PASS (bounded corpus) | Same retained snapshots re-read after subsequent generation with full lake-inclusive fingerprint |

## Numerical integrity and determinism

| Criterion | Status | Evidence |
|---|---|---|
| Established regional corpus | PASS | 126/126 baseline/candidate component hashes and 18/18 structural identity records match |
| Pinned RG01-PIN digest | PASS | `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` asserted in complete Core suite |
| RG05 restriction and established aggregate digest | PASS | Status remains `UNSATISFIED_CONSTRAINTS`; exact `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec` assertion matches baseline and candidate in both modes |
| RG06/RG07 established identities | PASS | Existing digests remain in source tests/XML; both RG07 canonical crossings retained |
| Existing spillway thresholds/failure behavior | PASS | Direct boundary tests; production values unchanged |
| 16-attempt drainage repair cap | PASS | Source-verified existing coordinator; no code change |
| Combined terrain displacement budget | PASS | Existing and new boundary tests use the shared configured 100 m budget |
| Request-order independence vs cache-mode equality | PASS | Separate fresh-sequence and uncached/shared-contract assertions |
| Retained result stability | PASS | Lake-inclusive cached-snapshot reads after later requests |

## Architecture, verification and performance

| Criterion | Status | Evidence |
|---|---|---|
| `architectureCheck` | PASS | Module direction, core graphics isolation, root layout, automatic regional stage scope |
| Regional generation forbidden-dependency/cycle fixtures | PASS | Four existing negative categories detected; 119 regional-generation classes analyzed |
| Renderer lifecycle architecture gate | PASS | `:lwjgl3:terrainRendererArchitectureCheck`; GPU and cycle fixtures detected |
| Lake publication ownership | PASS | Existing snapshot/result boundary, defensive accessors/copies, retained-snapshot test |
| New lake-stage Detekt findings | PASS | Zero across ten current `RegionalLake*.kt` files in `regionalstage` |
| Full `check` / aggregate Detekt | FAIL (inherited) | Stops at `:core:detekt` with 272 findings; no threshold or suppression change |
| Complete functional test suites | PASS | 391 tests, 0 failures/errors/skips across 59 preserved XML files |
| Android compilation | PASS | `:android:compileDebugKotlin` exit 0 |
| Benchmark infrastructure tests | PASS | 26 Python tests, exit 0 |
| Current lake performance | NOT_PROVEN | No controlled lake performance campaign; historical routing statuses preserved |

## Phase result

Functional and scoped structural acceptance is `PHASE_3B4A41C1_REGIONAL_LAKE_CONTRACTS_CLOSED`. This does not qualify every physical lake or establish a performance pass. Consolidated lake-phase acceptance remains pending an owner decision about current lake performance uncertainty; see [performance observations](performance-observations.md).
