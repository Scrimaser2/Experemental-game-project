# Regional differential characterization

## Execution

Re-executed as part of the final functional suite (`:core:researchTest` 86 tests and
`:core:test` 287 tests, 0 failures, exit 0). No production numerical code changed in this phase.

## Covered properties (separate claims)

| Property | Test | Result |
|---|---|---|
| RG01-RG07 status and canonical identities across `uncached` and `shared-contracts` | `RegionalLakeDifferentialCharacterizationTest` | PASS |
| RG01-PIN pinned fingerprint `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` | `RegionalTerrainGeneratorTest` | PASS |
| RG05 `UNSATISFIED_CONSTRAINTS` and fingerprint `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec` | `RegionalLakeDifferentialCharacterizationTest` | PASS |
| RG06/RG07 digests reproduce the pinned values | `RegionalTerrainGeneratorTest` printed digests in the final suite output: RG06 `087bcf9baf2467b63d7f8d83fc901b36ddb2585b80e14eceb7a6f7eb23585b3b`, RG07 `d86ef80144cd3b208fca4f6fedfcb745c11811fa687d5bb15ae89ac7b48ad84b` - both equal the established pins | PASS |
| Canonical crossings `raster:22495:22321#crossing:0` and `raster:22495:22321#crossing:1` | `RegionalLakeDifferentialCharacterizationTest`, `RegionalRequestOrderVerificationTest` | PASS |
| Request-order independence with fresh provider/world contexts | `RegionalRequestOrderVerificationTest` | PASS |
| Shared-boundary constraints and transit ports | `RegionalTerrainGeneratorTest` | PASS |
| Retained snapshot stability | `RegionalRequestOrderVerificationTest`, new RP24/GH25 tests | PASS |

Pinned values are asserted by the tests themselves; no expected hash was changed.

## Result

No regional divergence. The exact historical "163 ordered observations" count is a report-level
metric and is not re-derived here; the underlying RG01-RG07 characterization tests passed in full.

## Limits

Established fixtures and default configuration only. Bounded/restricted outcomes (for example RG05
unsatisfied constraints) are not universal physical correctness.
