# Regional differential characterization

`RegionalLakeDifferentialCharacterizationTest`, 16,000 m region, 250 m L1, uncached and
shared-contract modes.

- Executed: `:core:researchTest --rerun-tasks` (raw XML preserved).
- 126 `RG_DIFF` + 18 `RG_IDENTITY` + 18 `RG_AGGREGATE` + 1 `RG07_CANONICAL` = 163 ordered lines
  (not 163 independent worlds).
- SHA-256 of the ordered stream:
  `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af`
- Protected expected value: identical. PASS.

Individual protected values re-verified from the actual XML:

| Case | Protected value | Observed |
|---|---|---|
| RG01-PIN (24301, 0,0) | `8c543d98...` | `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` (asserted by `:core:test` `RegionalTerrainGeneratorTest`; 288/288 PASS) |
| RG05 (229668, 13,18) | `f2d79e49...` | `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`, status `UNSATISFIED_CONSTRAINTS` |
| RG07 (285101) | `d86ef801...` | canonical crossings `raster:22495:22321#crossing:0`, `#crossing:1` retained |

GH25/RP24/RD22 retained instances, request-order/repeatability and the 141 characterization
categories are covered by the same suite; no universal numerical guarantee is claimed from
this bounded corpus.
