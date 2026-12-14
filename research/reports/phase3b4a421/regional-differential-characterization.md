# Regional differential characterization

## Corpus and execution

The `RegionalLakeDifferentialCharacterizationTest` was rerun on the unchanged production source `3a353d3c30d59e4b4f032f7037a88db8f93410b2`. It exercised the established RG01-PIN, RG01, RG02, RG03, RG04, RG05, RG06 and RG07 requests under both `uncached` and `shared-contracts`, using seeds 24301, 285101 and 229668, default hydrology/regional configuration, 16,000 m regions and the established 250 m L1 resolution. The case uses actual world generation, partitioning, contracts and `RegionalTerrainGenerator.generate`.

The test emitted 163 ordered observation lines covering regional component fingerprints, identities and outcomes. Assertions compare cache modes per request, preserve RG05's status and pinned digest, and require RG07's canonical crossing IDs. The differential case passed with 0 errors and 0 skips; the separate retained-publication case in the ordinary suite also passed.

## Observed equivalence

- All 163 output lines are byte-identical to the Phase 3B.4a.4.2 checkpoint; the extracted file SHA-256 is `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af`.
- All tested uncached/shared-contract component maps match.
- RG05 remains `UNSATISFIED_CONSTRAINTS` with aggregate digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`.
- RG07 retains `raster:22495:22321#crossing:0` and `raster:22495:22321#crossing:1`.
- The complete regional request-order verification separately exercises forward, reversed and seeded shuffled order with fresh providers/world contexts for each order; it retains snapshots across later requests and checks complete fingerprints, including lake-bearing RG04 and restricted RG05.

Raw extracted observations are `characterization/final-current-source/regional-corpus-fingerprints.txt`; complete XML is beside it and in `test-results/final-suite/core-researchTest/`. The preserved RT01–RT18 and LK01–LK32 tests execute as part of the final suites; this phase does not replace their reports.

## Limits

This verifies the established bounded corpus and execution modes. It does not imply qualification of all regions, all lake geometries, every unsupported path, or general physical validity. GH25/RP24 retained publication is now separately covered; performance remains `NOT_PROVEN`.
