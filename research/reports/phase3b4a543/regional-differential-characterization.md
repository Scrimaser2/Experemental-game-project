# Regional differential characterization

Fresh extraction from the final JUnit output (`:core:researchTest` system-out, emitted
order, LF-terminated, lines beginning with `RG`), hashed independently:

| Observation | Lines | SHA-256 | Pin | Result |
|---|---:|---|---|---|
| `RG*` aggregate stream | 163 | `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af` | `0305a74f…` | **match** |
| RG01-PIN generator aggregate (`REGIONAL_CHARACTERIZATION_SHA256`) | 1 | `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` | `8c543d98…` | **match** |
| RG05 aggregate | - | `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`, status `UNSATISFIED_CONSTRAINTS` | same | **match** |
| RG07 canonical crossings | - | `raster:22495:22321#crossing:0` and `#crossing:1` retained | same | **match** |

Breakdown of the 163 lines: 126 `RG_DIFF` + 18 `RG_IDENTITY` + 18 `RG_AGGREGATE` +
1 `RG07_CANONICAL`. Configuration: 16 km / 250 m L1, uncached/shared-contract modes.
The 163 lines are not 163 independent worlds. The first extraction attempt used the
`RG_` prefix and missed `RG07_CANONICAL` (162 lines, wrong digest); the correct prefix
`RG` reproduces the pin. That mistake and correction are recorded, not hidden.
