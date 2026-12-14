# Global differential characterization

Execution: final unfiltered suite (`:core:researchTest`, 86 tests, 0 failures),
test `HydrologyStateDifferentialCharacterizationTest` at candidate `b13a292`.
Seeds 24301 / 285101 / 229668, world 175, `HydrologyConfig()`, six fingerprint
schemas per seed (conservative hydrology, effective graph, independent
validation, physical inventory, regional partition, regional contract;
representative regions 10,19 / 11,16 / 13,18).

Extraction: `HYDROLOGY_STATE|…` lines from the test's JUnit XML `system-out`,
in emitted order, LF-terminated (`raw/final/differential/global-regional-state-fingerprints.txt`).

Result: **18/18 exact.** Extracted SHA-256
`3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41`, byte-identical
(`diff` empty) to the Phase 3B.4a.421 baseline file. No expected fingerprint was
updated. The candidate change is a package-only relocation (byte-identical
bodies); no numerical divergence exists to isolate.
