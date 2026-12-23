# Numerical pins (Phase 3B.4a.5.6)

No production numerical code changed in 5.6 (`protected-diff.md`), so every historical pin is
carried. Where a pin could be recomputed from this revision's fresh test output, it was recomputed
with the original contract script; nothing was re-pinned from a candidate value.

| Pin | Value | 5.6 evidence |
|---|---|---|
| Global qualification | 18/18 lines, SHA-256 `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41` | **Recomputed** from fresh `:core:researchTest` XML with `research/reports/phase3b4a544/verification-scripts/verify_pins.py` (original contract): 18 lines, hash equal |
| Regional qualification | 163/163 (126 RG_DIFF + 18 RG_IDENTITY + 18 RG_AGGREGATE + 1 RG07_CANONICAL), SHA-256 `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af` | **Recomputed** by the same script: 163 lines, hash equal |
| RG01 | `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` | 18 RG01 lines; aggregate asserted by the passing `RegionalTerrainGeneratorTest` (`rg01_asserted_by_passing_test: true`) |
| RG05 | `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`, status `UNSATISFIED_CONSTRAINTS` | Present in both cache modes; not converted to PASS |
| RG07 raster | `22495:22321` with crossings `0` and `1` | Both crossing identities reproduced |
| Headless fingerprint | `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1` | **Independently recomputed** as `sha256` of the `HEADLESS_RESULT` value (without prefix/newline); six negative controls and the permitted control re-executed |
| Legacy | 32,003,590 bytes, SHA-256 `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121`, D∞ `bcd68fc79cc83251dbe6f375af62f793d26a7f5175c6f2bca6ac53a252209eea` | Payload available and byte/hash verified (`phase3b4a544-closeout-work/runs/legacy-ref-output.txt`); no production numerical diff since the start revision, so the 5.4.4 pair comparison stays relevant. Legacy and Conservative were not mixed |

Raw pin recomputation: `raw/junit-identity/numerical-pins-5.6.json`.

Performance statuses remain verbatim: routing `BLOCKED_REPEATABILITY`, lake `NOT_PROVEN`,
owner-approved deferral to Phase 3B.4a.6. No performance claim is made.
