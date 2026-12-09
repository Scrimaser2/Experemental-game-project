# Determinism verification

- Pinned seed 24301 region `(0,0)` remains SHA-256 `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` — the exact full digest is asserted in packaged `RegionalTerrainGeneratorTest.kt`.
- RG05 / seed 229668 region `(13,18)` retains digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec` and status `UNSATISFIED_CONSTRAINTS`.
- RG06 seed 24301 region `(21,0)` focused digest `087bcf9baf2467b63d7f8d83fc901b36ddb2585b80e14eceb7a6f7eb23585b3b`, PASS, bounds 336000,0–350000,16000, size 56×64.
- RG07 seed 285101 transfer `raster:22495:22321`, crossing IDs `#crossing:0/1`, digest `d86ef80144cd3b208fca4f6fedfcb745c11811fa687d5bb15ae89ac7b48ad84b`.
- Established RG01–RG05 baseline/extracted comparison: 350/350 exact component hashes. Counterbalanced A/B/C: each block has 700 keyed hashes per run, with zero A/B, B/C, or A/C mismatches. Supplemental final C hashes equal primary C.
- Repeated generation, uncached/shared-contract mode equality, request-order independence, and retained publication stability are separately checked.

The exact pinned value is preserved by the test assertion and source snapshot; no abbreviated value is treated as the evidence itself.
