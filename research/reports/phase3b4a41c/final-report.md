# Phase 3B.4a.4.1c — Regional Lake Orchestration

**Final verdict:** `PHASE_3B4A41C_REGIONAL_LAKE_ORCHESTRATION_PARTIALLY_ACCEPTED`

## Outcome

Regional lake-specific orchestration now has bounded stage owners for authoritative geometry preparation, lake terminal identity, cascade indexing, external spillway setup, route destination integration, measured spillway feedback, shoreline construction, wet/dry bathymetric reconciliation, flow evidence, lake water balance, graph integration and shoreline qualification. `RegionalTerrainGenerator.generate` still coordinates the real interleaved regional workflow and retains substantial generic orchestration.

The extraction preserves the key sequence: lake routing inputs precede workspace construction; base drainage precedes measured overflow; accepted spillway imports may cause conditional re-drainage; bounded repair precedes routing publication; shoreline and bathymetry consume final conditioned terrain; accounting, graph checks and regional qualification consume completed evidence. No universal lake context or new mathematical kernel was introduced.

## Revisions

| Role | Revision / identity |
|---|---|
| Exact task baseline | `3f1115075dffcda0276b7c8e6302c9312f586ad5` |
| Historical routing production implementation | `08661c4dc1f9e730826fab9a6a65d7560fe43e43` |
| Baseline generator SHA-256 | `8ea53beac931fe8b0eaac616e7e0e562e9362669ead18eabd4d60291c66b2f78` |
| Production extraction commit | `0b7ed4ef6134ba6d914e0805b9e3e9ab6e0da102` |
| Focused characterization commit | `e6ef744903503b4893f7ecde034be54ba22eddd6` |
| Candidate generator SHA-256 | `3dc32a36281183562150f315807c3c2b35e256e31e1e05b22b47813d36b0fe4f` |
| Evidence content commit | `fc391e89bea928d8038f7bb11d3730df4eb86252` |

## Functional and deterministic evidence

- Nine new direct orchestration tests cover terminal collision, cascade first/final indexes and duplicate claims, route destination, external import ownership/coupling, physical crossing tolerance, measured overflow/mismatch, cascade port flow, lake water balance, shoreline construction, shared wet/dry budget, independent flood measurement, over-budget wet correction, dry skip and ordered first failure.
- Existing `RegionalLakeContractTest`, graph assembly and generator tests passed in the integrated run. They retain coverage for fractional footprints, canonical shoreline geometry, graph validation, bathymetry contracts, flow accounting and real regional results.
- The bounded baseline/candidate harness returned 42 matching field hashes across RG01, RG04 and expected-unsatisfied RG05, for two cache modes and seven components. The expected regional statuses were retained.
- Request-order tests use fresh provider/world contexts per order and assert stable retained snapshot fingerprints for their fixtures.
- The full LK01–LK32 and RG01–RG07 differential corpus is not complete. LK13, LK15 and LK17 are not run; several other LK categories and general RG cases remain partial. See the acceptance and characterization matrices.

## Geometry, budget and qualification

The shoreline and bathymetry stages reuse existing mathematical selectors, rasterizer, flood measurer and auditor. Wet correction and dry reconciliation share `RegionalTerrainConfig.maxConditioningM`; the default remains 100 m. Direct assertions cover a combined 90.01 m wet displacement, an over-budget wet result, and the historical dry no-op branch. Independent terrain-threshold flood measurements remain distinct from allocated fractional area.

`RegionalQualification` remains the owner of overall status and precedence. Unsupported geometry and first-failure semantics remain visible. These checks do not claim complete physical lake qualification.

## Complexity and static analysis

The generator `generate` method improved from cyclomatic complexity 303 to 156, cognitive complexity 296 to 151, and Detekt long-method count 963 to 630. The extracted stage files have no Detekt findings, but `generate` and the overall generator still exceed configured thresholds.

Baseline and candidate `detektMain` each report 126 findings. Full `./gradlew check` fails at `:core:detekt` with 272 aggregate findings. No repository-wide Detekt acceptance is claimed.

## Verification

- Integrated functional suite: 152 tests in 20 XML files, 0 failures/errors/skips; focused `RegionalTerrainGeneratorTest`: 11 pass; nine new lake tests are included in the integrated suite.
- Benchmark infrastructure Python tests: 26 pass.
- Android Kotlin compile: pass (SDK XML v4 warning).
- `architectureCheck`: pass; 115 discovered regional-generation classes and all four expected negative fixture classes detected.
- `check`: fail on inherited Detekt findings, architecture gate passed.

## Performance status

The phase ran only a bounded one-sample observation with no warmup. Timing varied across cases; no regression or equivalence conclusion follows. Current lake performance is `NOT_PROVEN`.

Preserved historical statuses:

```text
Regional routing historical performance: BLOCKED_REPEATABILITY
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current lake phase performance observations: NOT_PROVEN
```

The complete protocol, single-sample raw values and limitations are in `performance-observations.md`. No full historical campaign ran.

## Remaining work and next step

Directly characterize invalid overflow, incompatible source ownership, and multi-lake partial mutation; complete partial LK and RG baseline/candidate cases; and preserve inherited Detekt debt for the architecture/CI phase. The next recommended phase is **3B.4a.4.2 — Global and Regional Hydrology Component Decomposition**, based on the remaining generic orchestration and global hydrology dependencies. Subsequent roadmap sequencing remains 3B.4a.5 architecture qualification, then 3B.4a.6 allocation/performance profiling.

This phase delivers a meaningful structural extraction with bounded evidence; scoped acceptance remains partial because characterization, static analysis and performance gates are not fully closed.
