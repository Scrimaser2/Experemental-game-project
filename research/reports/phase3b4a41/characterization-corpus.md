# Characterization corpus

Configuration: `WorldModelGenerator(175)`, default `HydrologyConfig` and `RegionalTerrainConfig`, 16 km ownership regions, 250 m L1 cells. Baseline runtime source was committed HEAD `b0183f0`; the pre-existing digest's original baseline source was `f5887cc`.

| ID | Seed / region | Scenario and executed path | Baseline status | Final status | Equivalence |
|---|---|---|---|---|---|
| RG01 | 24301 / `(0,0)` | Existing pinned lake-free real provider; source, elevation, drainage, accumulation and ledger raw bits | PASS | PASS | `EXACT_EQUIVALENCE`, SHA-256 `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` |
| RG02 | 285101 / `(11,16)` | Spatial boundary transit; port embedding and transit routing | PASS | PASS | Baseline status preserved; 7 final field components match across uncached/shared-contract modes; cross-version component equality `NOT_RUN` |
| RG03 | 285101 / `(12,16)` | Adaptive routing and regional generation | PASS | PASS | Baseline status preserved; final mode equality exact; cross-version component equality `NOT_RUN` |
| RG04 | 24301 / `(9,14)` | Lake 46 footprint/shoreline and scoped balance | PASS | PASS | Baseline status preserved; final mode equality exact; cross-version component equality `NOT_RUN` |
| RG05 | 229668 / `(13,18)` | Known unsatisfied physical constraints | `UNSATISFIED_CONSTRAINTS` | `UNSATISFIED_CONSTRAINTS` | Aggregate fingerprint exact: `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec` |
| RG06 | world-edge partial region | Partial world-edge generation | — | — | `NOT_RUN` |
| RG07 | adjacent regions / shared canonical feature | Region pair and request-order comparison | — | — | `NOT_RUN` |

The final benchmark writes seven deterministic component hashes per case (run identity; terrain and sources; drainage and destinations; physical ports and connectors; adaptive refinement; lake network and transfers; lake geometry and bathymetry) to `field-hashes.csv`. Hashes include canonical IDs, ordered structural fields, numeric bit patterns, route vertices, footprint geometry, bathymetry, and qualification-facing terms. They match exactly between the two final request modes. Baseline component hashes were not captured for RG02–RG04; status equality is not claimed as field equivalence.

Existing real lake, adaptive, and transit assertions plus standalone numerical source, ledger and qualification fixtures were also run. A single pinned aggregate is not treated as coverage of every omitted field or scenario.
