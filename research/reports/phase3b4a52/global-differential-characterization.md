# Global differential characterization

Execution: final unfiltered suite (`:core:researchTest`, 86 tests,
0 failures) at the Phase 3B.4a.5.2 candidate,
`HydrologyStateDifferentialCharacterizationTest`. Seeds 24301 / 285101 /
229668, world 175, default `HydrologyConfig()`, six component schemas per
seed (global conservative hydrology, effective graph, independent
validation, physical inventory, regional partition, regional contract;
representative regions 10,19 / 11,16 / 13,18).

Extraction: all 18 `HYDROLOGY_STATE|…` lines from the test's JUnit XML
`system-out`, in emitted order, LF-terminated
(`raw/final/differential/global-regional-state-fingerprints.txt`).

Result: **18/18 exact.** Extracted SHA-256
`3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41` —
identical to the established value and byte-identical (`diff` empty) to the
Phase 3B.4a.5.1 final extraction. No expected fingerprint was updated; no
first-divergence investigation was triggered. The only production change
(`TerrainResolutionProfile.PROFILES` unmodifiable wrapper) does not touch
global hydrology inputs, order, arithmetic, or identities, and the corpus
confirms it.
