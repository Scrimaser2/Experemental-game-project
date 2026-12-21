# Architecture qualification and pins (5.4.4)

Date: 2026-12-21. Fresh gates on `9af723178cf5879ff206e86d99399fd03520679e`.
Evidence: `raw/logs/root-check.log` (architecture tasks), `raw/pins-verify.json`.

## Architecture graph (fresh)

| Scope | Classes | Exact packages | Package edges | SCCs |
|---|---:|---:|---:|---:|
| core | 708 | 8 | 13 | 0 |
| rendering | 38 | 10 | 3 | 0 |
| lwjgl3 | 49 | 11 | 8 | 0 |
| research | 17 | 10 | 6 | 0 |
| android-debug | 1 | 11 | 1 | 0 |
| android-release | 1 | 11 | 1 | 0 |
| **combined** | **813** | **12** | **30** | **0** |

Matches the frozen baseline (813/12/30/0, core 708, standalone research 17). The
architecture rules, thresholds and negative controls are unchanged; ARCH-001..025
executed in the root check with all rule fixtures detected.

## Characterization pins recomputed from fresh JUnit XML

| Observation | Lines | SHA-256 | Pin matches |
|---|---:|---|---|
| `HYDROLOGY_STATE\|` stream | 18 | `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41` | yes |
| `RG*` stream | 163 | `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af` | yes |
| RG05 aggregate | - | `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec` | yes, status `UNSATISFIED_CONSTRAINTS` |
| RG07 canonical crossings | - | `raster:22495:22321#crossing:0`, `#crossing:1` | yes |
| RG01-PIN aggregate | - | `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` | asserted by passing `RegionalTerrainGeneratorTest` |

Regional breakdown: 126 `RG_DIFF` + 18 `RG_IDENTITY` + 18 `RG_AGGREGATE` + 1
`RG07_CANONICAL`. The 163 lines are not 163 independent worlds.

## Headless runtime

- Distinct JVM inside the root check, classpath isolated (no graphics/research/test
  archives).
- `HEADLESS_RESULT=seed=24301|lakes=51|lake-owners=1229|nodes=12338|edges=11989|terminals=347|regions=484|partition=7ebc169c…|contract=1c6782d7…|region=0,0:PASS|region-cells=4096`
- Pin: SHA-256 of the value (without the `HEADLESS_RESULT=` prefix) is
  `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1` - exact match,
  recomputed independently.
- Six negative controls detected (wrong fingerprint; forbidden graphics entry;
  neutral-named Android archive; research archive; test archive; unreadable archive)
  and the permitted neutral archive control accepted.

## Protected source

The protected production diff against the 5.4.3 baseline is empty. The Detekt
configuration hash is unchanged. The seven inherited Rendering findings are the only
static findings (see `static-analysis-before-after.md`).
