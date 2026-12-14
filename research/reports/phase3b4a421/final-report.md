# Phase 3B.4a.4.2.1 — Final report

## Verdict

`PHASE_3B4A421_GLOBAL_REGIONAL_HYDROLOGY_VERIFICATION_COMPLETE`

Final production source revision: `3a353d3c30d59e4b4f032f7037a88db8f93410b2` (unchanged). Task test commit: `f3168e7f0bfa0fd0ef3b3a2805c6dc8948028826`. Historical baseline: `51c863afd9d615b351a029a9a544373602c4ffbe`.

The 31 targeted GH/RP/RD/RO rows now have direct executable evidence. No production defect was demonstrated, so no production file changed. The prior partial decomposition verdict is preserved and not rewritten: this phase closes characterization gaps only. Current hydrology performance remains `NOT_PROVEN`, and inherited Detekt/root-check failures remain.

## What changed

Task-owned tests only, under `core/src/test/kotlin/com/dungeonMaster/terrainresearch/`:

- `GlobalBasinCascadeContractTest` — GH03, GH05, GH06, GH08, GH10.
- `EffectiveHydrologyOrderingAndSpatialTest` — GH15, GH18, plus legacy duplicate-node first-wins evidence.
- `RegionalDrainageContractTest` — RD01, RD02, RD03, RD05, RD07, RD10, RD21, RD22.
- `RegionalPartitionContractTest` — RP01 (via retained inventory evidence), RP08, RP11, RP17, RP21, RP22.
- `RegionalOrchestrationEvidenceContractTest` — RO01, RO02, RO07, RO11, RO12, RO13, RO14, RO16.
- `GlobalHydrologyRetainedContractTest` — GH25, RP24 and direct physical-inventory reconciliation over size 175.

No algorithm, threshold, tolerance, message, fingerprint, failure status, abstraction or Gradle dependency was changed. No Detekt suppression or baseline was touched.

## Observations recorded without production change

- Legacy topology can contain repeated ocean/boundary node IDs. `GlobalHydrologyRetainedContractTest` proves every duplicate group has one kind and one storage value, and that the published graph keeps first declaration order with unique IDs.
- `EffectiveHydrologyFlowPropagation.propagate` retains an unused `nodeById` map. It is unchanged and recorded in `remaining-debt.md` for Phase 3B.4a.6.
- `ConservativeBasinCascadeTopologyPreparation.traceBasinOutlet` retains `require(steps <= total)`, which is unreachable on the current bounded path. It is characterized, not repaired.
- The `GlobalBasinCascadeContractTest` GH03 bottom elevation is asserted with `1e-4` tolerance because precipitation scaling introduces a `5.2e-6` difference (`350.0000052`); the exact arithmetic terms remain asserted at `1e-12`.
- The GH08 synthetic chain carries a 10 m lake band but no lake precipitation or evaporation terms. B's only additional inflow is A's 1000 m³/year overflow, so the frozen B overflow and terminal discharge are 1000 (not 1010/1020). The fixture asserts the solver's actual current behavior; it does not claim a mathematical change.

## Characterization results

- Global differential: six schemas over seeds 24301, 285101 and 229668 — **18/18 exact**.
- Global fingerprint output SHA-256: `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41`, byte-identical to Phase 3B.4a.4.2.
- Regional corpus: **163 observations**, RG01–RG07 in `uncached` and `shared-contracts`, unchanged.
- RG05 remains `UNSATISFIED_CONSTRAINTS` with digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`.
- RG01-PIN digest `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd`; RG06 `087bcf9baf2467b63d7f8d83fc901b36ddb2585b80e14eceb7a6f7eb23585b3b`; RG07 `d86ef80144cd3b208fca4f6fedfcb745c11811fa687d5bb15ae89ac7b48ad84b`.
- RG07 crossings retain `raster:22495:22321#crossing:0` and `raster:22495:22321#crossing:1`.
- GH25 world A is size 175, seed 24301, 16,000 m regions; world B is seed 285101. Retained global/partition/contract fingerprints survive world B generation, graph B, inventory B, partition B and contract B; rematerializing contract A equals the retained contract; world B differs.

Across all 91 rows: **91 PASS, 0 PARTIAL, 0 NOT_PROVEN, 0 FAIL, 0 NOT_RUN**, up from 60/29/2/0/0. Row-level evidence is in the four category matrices; aggregate suite success is not used to promote any row.

## Verification

| Suite / gate | Outcome |
|---|---|
| `:core:test` | 282 tests, 45 XML, 0 failures/errors/skips |
| `:core:researchTest` | 86 tests, 7 XML, 0 failures/errors/skips |
| `:rendering:test` | 29 tests, 6 XML, 0 failures/errors/skips |
| `:lwjgl3:test` | 30 tests, 8 XML, 0 failures/errors/skips |
| Total | 427 tests, 66 XML, 0 failures/errors/skips |
| `architectureCheck` | PASS, exit 0 |
| `:lwjgl3:terrainRendererArchitectureCheck` | PASS, exit 0 |
| `:android:compileDebugKotlin` | PASS, exit 0 |
| `:core:detektMain` | FAIL, 92 inherited findings |
| `:core:detekt` | FAIL, 238 inherited findings |
| `:research:detekt` | FAIL, 18 inherited findings |
| Root `check` | FAIL, inherited Detekt findings only |

Exact commands, XML hashes and toolchain details are in [reproduction.md](reproduction.md), [complete-test-suite-inventory.md](complete-test-suite-inventory.md), [architecture-tests.md](architecture-tests.md) and [static-analysis.md](static-analysis.md).

## Residual risks and limits

- All 91 PASS rows characterize the current bounded corpus and fixtures. They do not qualify every generated geography, and they do not change the prior decomposition acceptance boundary.
- Performance is not measured. Historical routing `BLOCKED_REPEATABILITY`, lake `NOT_PROVEN` and the owner deferral to Phase 3B.4a.6 remain exact.
- Detekt/root `check` failures are inherited and unchanged; this phase does not claim repository-wide static-analysis acceptance.
- The `RegionalTerrainGenerator` coordinator remains long and above the review LOC target; it is not hidden or reclassified by this verification.

## Review map

- [Acceptance matrix](acceptance-matrix.md)
- [Global matrix](global-characterization-matrix.md)
- [Partition matrix](partition-characterization-matrix.md)
- [Drainage matrix](drainage-characterization-matrix.md)
- [Regional orchestration matrix](regional-orchestration-characterization-matrix.md)
- [Global differential](global-differential-characterization.md)
- [Regional differential](regional-differential-characterization.md)
- [Hydrology architecture](hydrology-architecture.md)
- [Architecture gates](architecture-tests.md)
- [Static analysis](static-analysis.md)
- [Performance observations](performance-observations.md)
- [Remaining debt](remaining-debt.md)
