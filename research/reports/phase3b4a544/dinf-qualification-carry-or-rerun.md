# D-infinity qualification: carried evidence, independent verification

Date: 2026-12-21.

## Retained evidence (verified byte-for-byte in this phase)

| Item | Value |
|---|---|
| Observation archive (gzip) | 7,982,185 bytes |
| Decompressed | 37,192,257 bytes, 435,953 lines |
| Decompressed SHA-256 | `bcd68fc79cc83251dbe6f375af62f793d26a7f5175c6f2bca6ac53a252209eea` |
| Observation harness SHA-256 | `02835064328074dc7c5205ff6357f4f4769562ea0395e8673c3ead4a472960c1` |
| Harness copy | `verification-scripts/DInfinityRawBitObservationTest.kt` |
| Controls script | `verification-scripts/dinf_controls.py` (SHA-256 `37fd56e3…`) |
| Controls receipt | `raw/dinf-controls.json` (observations SHA `bcd68fc…`, single-bit / receiver / terminal / signed-zero / null-tag / order / digest controls detected) |

Independent reconstruction from the bytes
(`verification-scripts/dinf_verify_observations.py`, output
`raw/observations-dinf-verify.json`):

- 17 cases in the documented order (planar directions, boundary, peak, saddle,
  flat ranked/sink, coastal, random 16/32/350, three real-noise-175 seeds);
- OPT 216,754 records and REF 216,754 records, exactly equal per case
  (`opt_ref_equal_per_case=true`, no mismatched case);
- ACCDIGEST 17, ACC 2,379, TOPO 13, BALANCE 17, INVALID 2.

## Fresh execution

The 5.4.3 logs for the original harness executions are empty (0 bytes), so they are
not claimed as actual captures. The retained observation stream, harness and
controls are sufficient to re-verify the recorded equality, and the D-infinity
algorithm was not modified by this phase (the changes are provenance capture and the
Python comparator). A fresh two-side rerun was not performed in this session; it is
listed as `CARRIED_VERIFIED` with the dependency argument, not as a fresh run. No
product mutation was made.

## Independent check of controls receipt

`raw/dinf-controls.json` records each mutation as detected by strict line
comparison against the real-noise-175-24301 OPT block, including raw-bit
single-bit, receiver, terminal, signed-zero, null tag, order swap and digest
changes. These are negative controls, not new physics.
