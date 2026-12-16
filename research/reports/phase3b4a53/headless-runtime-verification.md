# Headless runtime verification - Phase 3B.4a.5.3

Gate: `:core:headlessRuntimeQualification` (ARCH-024), executed in Checkpoint H on the final
production revision (see `raw/final/` logs for the run record).

Unchanged contract: separate-JVM Core execution, default seed 24301, world 175, region 0,0,
16,000 m region size, 250 m L1 cells; pinned payload fingerprint
`7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1`; all six negative controls
plus the permitted controls enforced; actual classpath *contents* (including multi-release
JAR entries) classified, not artifact names; the verification-only launcher remains isolated
in `core/src/headlessTest` and is not a production dependency.

The only headless-source change in this subphase is the mechanical migration of its
`RegionalTerrainGenerator.generate(...)` call to the grouped
`RegionalTerrainGenerationRequest` (one import + call-site regrouping); the pinned
expectations were not edited. The headless pin is a bounded smoke aggregate and is not used
as a substitute for the numerical differential corpora.
