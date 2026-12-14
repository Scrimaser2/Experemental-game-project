# Global hydrology differential characterization

## Execution

- Baseline source: `51c863afd9d615b351a029a9a544373602c4ffbe`.
- Current source at execution: `3a353d3c30d59e4b4f032f7037a88db8f93410b2` (unchanged production source; test commit `f3168e7`).
- Harness: `HydrologyStateDifferentialCharacterizationTest`, schema set `global-hydrology-state-v1`, `effective-hydrology-state-v1`, `global-validation-state-v1`, `physical-inventory-state-v1`, `regional-partition-state-v1`, and `regional-contract-state-v1`.
- Configuration: `WorldModelGenerator(175)`, default `HydrologyConfig`, 16,000 m region size; seeds 24301, 285101 and 229668 with regions (10,19), (11,16) and (13,18).
- Final execution: one researchTest case, 0 failures, 0 errors, 0 skips; all 18 per-seed component fingerprints are asserted against values frozen from the unchanged baseline.

## Outcome

All 18/18 component comparisons matched exactly. The fingerprint inputs include conservative lake solutions, lake ownership and inputs, cascade node order, terminal discharge, every routing receiver and conditioned-surface raw bits; effective nodes/edges/sources/losses/terminals/lake equilibria and receiver/surface/ownership arrays; ordered graph and spatial audits; physical inventory records; canonical partition transfers/accounting/ledgers; and the selected regional contract.

The current raw observations are in `characterization/final-current-source/global-regional-state-fingerprints.txt` with SHA-256 `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41`, byte-identical to the Phase 3B.4a.4.2 checkpoint. Complete JUnit XML is in `characterization/final-current-source/TEST-com.dungeonMaster.terrainresearch.HydrologyStateDifferentialCharacterizationTest.xml`. The same case is included in `test-results/final-suite/core-researchTest/`.

## Scope limits

These are component fingerprints of final published states, not full per-cell archival exports. Baseline equality establishes structural equivalence for this bounded corpus, not universal physical correctness. The retained-publication property that the prior report left open is now separately covered by `GlobalHydrologyRetainedContractTest` (GH25/RP24); this differential test itself still does not retain every intermediate stage array.
