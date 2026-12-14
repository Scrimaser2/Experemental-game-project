# Phase 3B.4a.4.2 — Final report

## Verdict

`PHASE_3B4A42_GLOBAL_REGIONAL_HYDROLOGY_DECOMPOSITION_PARTIALLY_ACCEPTED`

Final production source revision: `3a353d3c30d59e4b4f032f7037a88db8f93410b2`. Task baseline: `51c863afd9d615b351a029a9a544373602c4ffbe`. Initial implementation checkpoint: `939b705`.

The principal global and regional responsibilities were decomposed without changing established mathematical policy. Final differential and functional suites pass. The verdict remains partial because direct characterization still has explicit gaps, the global retained-result contract is not proven, and repository-wide Detekt/check remain failed. Current performance is not qualified.

## What changed

The production decomposition now has explicit owners for:

- Global conservative basin routing preparation, basin physical terms, terrestrial runoff traversal, deterministic cascade topology, lake equilibrium orchestration and cascade publication.
- Separate conservative and legacy effective graph topology preparation, explicit flow policies, conservative spatial path reconstruction, and independent graph/world/spatial audit stages.
- Regional physical inventory validation, exact region ownership, physical path contribution aggregation, canonical crossing geometry, logical lake accounting allocation, regional ledger assembly, partition identity and contract materialization.
- Regional drainage input/topology checks, priority flood, authoritative destination checks, fill/breach selection and flow accumulation.
- Generic regional ownership and destination preparation, shared-boundary conditioning, generic source-budget observation, generic flow evidence separate from lake cascade corrections, detailed mismatch diagnosis, connector qualification, ordered failure messages and final physical port publication.

`ConservativeHydrologyResolver.resolveTerrain`, `EffectiveHydrologyGraphBuilder`, `EffectiveHydrologyValidator`, `ConservativeRegionPartitioner`, `RegionalPartitionResult.contract`, `RegionalDrainageResolver.resolve` and `RegionalTerrainGenerator.graphIdentity` remain compatible entrypoints. `RegionalTerrainGenerator.generate` remains the coordinator for interleaved route/lake/drainage feedback and final publication. It does not own the extracted graph, partition or drainage kernels.

## Numerical and ownership preservation

The refactor preserves receiver, lake, source, loss, edge, transfer and crossing identities; deterministic traversal, priority ordering and summation order; conservative versus legacy physical policy differences; independent validation; lake accounting versus physical raster transfer; existing thresholds and failure semantics; and the RG05 unsupported result. No previously restricted geography was qualified.

Mutable basin/runoff and regional routing workspaces remain local to their single solve. The routing workspace still publishes completed state and drops aliases before diagnostics/snapshot assembly. No final result contract was changed to retain an active mutable workspace.

## Characterization results

- The final global research test compared six global-to-contract schemas over seeds 24301, 285101 and 229668: **18/18 exact fingerprints**.
- The regional lake differential replay covered RG01-PIN, RG01–RG07 in `uncached` and `shared-contracts`: **163 observations**, all assertions passed.
- RG05 remains `UNSATISFIED_CONSTRAINTS` with pinned digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`.
- RG07 retains `raster:22495:22321#crossing:0` and `raster:22495:22321#crossing:1`.
- Existing regional order verification rebuilt fresh contexts for forward, reverse and deterministic shuffled request order and retained results across later requests. It includes lake-bearing RG04 and restricted RG05.
- Region enumeration tests compare canonical partition identities for forward, reverse and seeded shuffle order.
- GH/RP/RD/RO evidence and uncovered edges are itemized in the linked matrices; earlier RT01–RT18 and LK01–LK32 reports remain intact.

Across the 91 GH/RP/RD/RO matrix rows, 60 are `PASS`, 29 `PARTIAL`, and 2 `NOT_PROVEN`; none are hidden or converted to PASS through suite-level totals.

The exact field/schema scope and limitations are in [global differential](global-differential-characterization.md), [regional differential](regional-differential-characterization.md) and [determinism verification](determinism-verification.md).

## Verification

| Suite / gate | Outcome |
|---|---|
| `:core:test` | 249 tests, 39 XML, 0 failures/errors/skips |
| `:core:researchTest` | 86 tests, 7 XML, 0 failures/errors/skips |
| `:rendering:test` | 29 tests, 6 XML, 0 failures/errors/skips |
| `:lwjgl3:test` | 30 tests, 8 XML, 0 failures/errors/skips |
| Total functional suite | **394 tests, 60 XML, 0 failures/errors/skips** |
| Benchmark Python unit tests | 26 tests, pass |
| `architectureCheck` | PASS; scopes include 68 global hydrology, 394 geography and 121 regional generation classes |
| `:lwjgl3:terrainRendererArchitectureCheck` | PASS; forbidden Mesh/cycle fixtures detected |
| `:android:compileDebugKotlin` | PASS; SDK XML version warning only |
| Core `detektMain` / Core full Detekt | FAIL, 92 / 238 findings |
| Root `check` | FAIL due Detekt findings in Core (238), LWJGL (4), Rendering (7) and Research (18) |

Normalized Core finding comparison reports 34 fewer current identities and zero new identities in both main and full-core scopes. The extracted stage files introduce no unresolved main Detekt findings. No rule, threshold, suppression or baseline was weakened. Full XML and checksums are retained under `test-results/final-suite/complete-final-rerun/`; architecture output is in `architecture-tests/` and Detekt reports in `static-analysis/`.

## Complexity and remaining coordinator

`RegionalTerrainGenerator.kt` fell from 922 to 631 physical lines. Detekt `generate` LOC fell 630→450, cognitive complexity 151→36 and cyclomatic complexity 156→37. The coordinator is still above the preferred 250–350 LOC target and retains Detekt findings. It remains large because it owns the ordered, interleaved stage sequence and early partial-result publication; moving that body wholesale would not decompose the responsibility. See [remaining generator responsibilities](remaining-generator-responsibilities.md).

## Performance and qualification

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology performance: NOT_PROVEN
Repository-wide Detekt: FAIL
Full repository check: FAIL
```

No matched before/after benchmark was run in this phase, and no broad historical routing/lake campaign was restarted. The historical deferral is not a pass. Existing physical restrictions remain. This phase does not claim complete physical qualification, performance qualification, repository-wide architecture governance acceptance, gameplay readiness or universal numerical correctness.

The historical phase verdicts remain `PHASE_3B4A41B_REGIONAL_ROUTING_PARTIALLY_ACCEPTED`, `PHASE_3B4A41B1_REGIONAL_ROUTING_ACCEPTANCE_PARTIALLY_CLOSED`, `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`, `PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY`, `PHASE_3B4A41C_REGIONAL_LAKE_ORCHESTRATION_PARTIALLY_ACCEPTED` and `PHASE_3B4A41C1_REGIONAL_LAKE_CONTRACTS_CLOSED`. Details and exact historical allocation/repeatability debt are in [owner-performance-deferral.md](owner-performance-deferral.md).

## Remaining gaps and recommended next phase

GH25 and RP24 retained-global/partition stability remain `NOT_PROVEN`; selected basin, partition, invalid drainage and orchestration edge cases remain `PARTIAL`. These gaps and the existing inherited Detekt debt are listed in [remaining debt](remaining-debt.md).

The principal hydrology computational responsibilities are now extracted. The next recommended phase is **Phase 3B.4a.5 — Architecture Qualification and Static Analysis Closure**. Phase 3B.4a.6 remains the authorized home for the deferred allocation/performance profiling, including historical routing repeatability and lake performance. No later phase was started.
