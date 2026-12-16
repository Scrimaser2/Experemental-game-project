# Global differential characterization - Phase 3B.4a.5.3

Protocol (unchanged from 5.1/5.2): `HydrologyStateDifferentialCharacterizationTest`
(core researchTest), seeds 24301/285101/229668, `WorldModelGenerator(175)`, default
`HydrologyConfig()`. All `HYDROLOGY_STATE|` lines extracted from the suite's JUnit
`system-out` in emitted order, LF-terminated.

Result at every checkpoint gate (A1 baseline, B, C, D, E, F, G and final H - see final logs):

- 18 observations, SHA-256
  `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41` - identical to the
  established expected value. No expected hash, schema, ordering or baseline file was edited.

The six schemas (conservative global hydrology, effective graph, independent validation,
physical inventory, regional partition, regional contract) therefore cover the Checkpoint B
refactors of the legacy pipeline (HydrologyResolver stages, NoiseFields sampler, BiomeResolver,
ConservativeLakeSolver) and the Checkpoint C graph construction byte-for-byte.
