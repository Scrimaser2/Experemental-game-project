# Regional differential characterization

## Corpus and execution

The final `RegionalLakeDifferentialCharacterizationTest` was rerun on the candidate after the global/regional component changes. It exercised the established RG01-PIN, RG01, RG02, RG03, RG04, RG05, RG06 and RG07 requests under both `uncached` and `shared-contracts`, using seeds 24301, 285101 and 229668, default hydrology/regional configuration, 16,000 m regions and the established 250 m L1 resolution. The case uses actual world generation, partitioning, contracts and `RegionalTerrainGenerator.generate`.

The test emitted 163 ordered observation lines covering regional component fingerprints, identities and outcomes. Assertions compare cache modes per request, preserve RG05's status and pinned digest, and require RG07's canonical crossing IDs. Both JUnit cases in the completed final research suite passed with 0 errors and 0 skips.

## Observed equivalence

- All 163 output lines match the preceding candidate checkpoint byte-for-byte; the extracted observation file has the same SHA-256 as the pre-flow-evidence-split checkpoint output.
- All tested uncached/shared-contract component maps match.
- RG05 remains `UNSATISFIED_CONSTRAINTS` with aggregate digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`.
- RG07 retains `raster:22495:22321#crossing:0` and `raster:22495:22321#crossing:1`.
- The complete regional request-order verification separately exercises forward, reversed and seeded shuffled order with fresh providers/world contexts for each order; it retains snapshots across later requests and checks complete fingerprints, including lake-bearing RG04 and restricted RG05.

Raw extracted observations are `characterization/final-current-source/regional-corpus-fingerprints.txt`; complete XML is beside it and in `test-results/final-suite/complete-final-rerun/core-researchTest/`. The preserved RT01–RT18 and LK01–LK32 tests execute as part of the final suites; this phase does not replace their reports.

## Limits

This verifies the established bounded corpus and execution modes. It does not imply qualification of all regions, all lake geometries, every unsupported path, or general physical validity. Per the new matrices, retained global result/partition stability and some exact synthetic edge cases remain open.
