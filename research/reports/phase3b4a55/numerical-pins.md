# Numerical pins

Phase 5.5 changes rendering presentation code only. It does not touch hydrology, geometry, seeds, arithmetic order or research tooling, so the historical numerical pins are carried unchanged from the 5.4.4 closeout and are not re-derived here. Re-running the full historical research corpus is explicitly out of scope for this phase.

| Pin | Value | Status in 5.5 |
|---|---|---|
| Global qualification | 18/18, SHA-256 `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41` | carried, unchanged code |
| Regional qualification | 163/163 (126 RG_DIFF + 18 RG_IDENTITY + 18 RG_AGGREGATE + 1 RG07_CANONICAL), SHA-256 `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af` | carried, unchanged code |
| RG01 | `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` | carried, asserted by the original test unchanged |
| RG05 | `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`, status `UNSATISFIED_CONSTRAINTS` | carried; not converted to PASS |
| RG07 raster | `22495:22321` with crossings `0` and `1` | carried |
| Headless fingerprint | `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1` plus six negative controls | carried; re-executed only as part of the root `architectureCheck` dependency |
| Legacy | 32,003,590 bytes, SHA-256 `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121`, D∞ `bcd68fc79cc83251dbe6f375af62f793d26a7f5175c6f2bca6ac53a252209eea` | carried with source dependency proof |

The renderer pixel pins added by this phase are separate from these scientific pins: they are visual presentation hashes for fixed seeds, not hydrology qualification.

Performance statuses remain verbatim: routing `BLOCKED_REPEATABILITY`, lake performance `NOT_PROVEN`, owner-approved deferral to Phase 3B.4a.6. No performance claim is made from this phase's wall times.
