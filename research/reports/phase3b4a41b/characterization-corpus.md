# Characterization corpus

Configuration follows the existing benchmark: `WorldModelGenerator(175)`, default hydrology/regional config, 16 km regions, 250 m L1 cells. Baseline is `1cda2f3`; candidate is `2253879`.

| ID | Seed / region | Scenario/path | Baseline → candidate | Field result |
|---|---|---|---|---|
| RG01-PIN | 24301 / `(0,0)` | Existing pinned lake-free generation | PASS → PASS | Exact pinned digest `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd`. |
| RG01 | 24301 / `(10,19)` | Lake-free regional generation | PASS → PASS | Seven components exact for 5 samples × 2 cache modes. |
| RG02 | 285101 / `(11,16)` | Spatial boundary transit | PASS → PASS | Seven components exact for 5 samples × 2 cache modes. |
| RG03 | 285101 / `(12,16)` | Adaptive routing; integrated local source and imported transit regression | PASS → PASS | Seven components exact; test asserts separate authoritative outlets. |
| RG04 | 24301 / `(9,14)` | Lake 46 scoped balance and shoreline processing | PASS → PASS | Seven components exact for 5 samples × 2 cache modes. |
| RG05 | 229668 / `(13,18)` | Known restricted physical constraints | `UNSATISFIED_CONSTRAINTS` → same | Exact aggregate digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`; restriction preserved. |
| RG06 | 24301 / `(21,0)` | Partial world-edge geometry, 14 km × 16 km | PASS → PASS | Focused routing fingerprint equal: `087bcf9b…3585b3b`; 56×64, no physical ports. |
| RG07 | 285101 / `(12,16)` | Adjacent source/destination regions sharing projected canonical crossings | PASS → PASS | Focused routing fingerprint equal: `d86ef801…ad84b`; IDs `raster:22495:22321#crossing:0` and `#crossing:1`. |

Across RG01–RG05, the baseline and candidate field-hash files contain 350 matching `(case, mode, sample, component)` keys and zero hash mismatches. The seven components are run identity, terrain/sources, drainage/destinations, physical ports/connectors, adaptive refinement, lake network/transfers, and lake geometry/bathymetry. `characterization/compare_runs.py` performs the exact comparison.


RG06 and RG07 used the same committed characterization test harness (`feef403`) on baseline `1cda2f3` and candidate production `2253879`; each 11-test generator suite passed. Their compact fingerprints are recorded in `characterization/edge-shared-feature-comparison.json`. They are focused routing fingerprints, not additional seven-component benchmark rows. Alternate request order remains unrun.
