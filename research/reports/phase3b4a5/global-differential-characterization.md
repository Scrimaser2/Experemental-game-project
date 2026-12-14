# Global differential characterization

## Execution

Re-executed as part of the final functional suite (`:core:researchTest`, 86 tests, 0 failures,
exit 0). No production numerical code changed in this phase, so the established baseline applies.

## Corpus

`HydrologyStateDifferentialCharacterizationTest` (research source set):

| Parameter | Value |
|---|---|
| Seeds | 24301, 285101, 229668 |
| World size | 175 × 175, `HydrologyConfig()` |
| Components per seed | 6 (conservative hydrology, effective graph, independent validation, physical inventory, regional partition, regional contract) |
| Comparisons | 18 (6 × 3 seeds), exact SHA-256 equality against source-derived baselines |
| Representative contract regions | 10,19 / 11,16 / 13,18 |

The test also asserts independent world validation and spatial-path audits for each seed.

## Result

**18/18 exact.** No divergence, no updated expected hash. Baseline and candidate are the same
revision for the numerical code; the phase changes are tests and verification infrastructure only.

## Limits

Six schema components per seed; this is the established corpus, not universal numerical
correctness. Request-order independence and retained-stability properties are separately covered by
other tests (`RegionalRequestOrderVerificationTest`, retained-contract tests).
