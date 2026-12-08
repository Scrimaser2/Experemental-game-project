# Characterization corpus

## Captured baseline

- Source revision: `f5887cca3aa7c86e96630eb79cecc82b9da4e10`.
- Seed: `24301`; default `HydrologyConfig`; `WorldModelGenerator(175)`; partition size 16,000 m; L1 cell size 250 m.
- The case is selected from real generated physical inventory: the first owned region outside flooded/lake ownership and routes into lake geometry. Observed region: `0,0`.
- Baseline status: `PASS`.
- Fields included: region/status/graph identity; raw IEEE-754 bit patterns for parent, original, conditioned elevation, precipitation, losses, local net runoff and drainage accumulation; integer drainage destinations; regional water ledger.
- Tolerance: exact bitwise equality for serialized numeric bits and exact structure. No tolerance comparison is used.
- SHA-256: `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd`.
- Result after elevation-field extraction: EXACT_EQUIVALENCE (same digest).

The compact hash is backed by the test's explicit field construction; it does not cover every map/list in `RegionalTerrainResult`. Existing regional generator tests separately exercise boundary ports, lake transit, drainage constraints and qualification. Full G01–G10 / H01–H24 coverage is NOT_RUN.

## Reproduction

`./gradlew :core:test --tests 'com.dungeonMaster.terrainresearch.RegionalTerrainGeneratorTest.seed 24301 lake free region characterization fingerprint'`

Do not treat this one region as broad physical qualification evidence.
