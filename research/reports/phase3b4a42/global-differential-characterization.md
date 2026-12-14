# Global hydrology differential characterization

## Execution

- Baseline source: `51c863afd9d615b351a029a9a544373602c4ffbe`.
- Candidate source at execution: task-owned implementation based on checkpoint `939b705`, including the subsequent generic flow evidence split.
- Harness: `HydrologyStateDifferentialCharacterizationTest`, schema set `global-hydrology-state-v1`, `effective-hydrology-state-v1`, `global-validation-state-v1`, `physical-inventory-state-v1`, `regional-partition-state-v1`, and `regional-contract-state-v1`.
- Configuration: `WorldModelGenerator(175)`, default `HydrologyConfig`, 16,000 m region size; seeds 24301, 285101 and 229668 with regions (10,19), (11,16) and (13,18).
- Final execution: one researchTest case, 0 failures, 0 errors, 0 skips; the test asserts all 18 per-seed component fingerprints against values frozen from the unchanged baseline.

## Outcome

All 18/18 component comparisons matched exactly. The fingerprint inputs include conservative lake solutions, lake ownership and inputs, cascade node order, terminal discharge, every routing receiver and conditioned-surface raw bits; effective nodes/edges/sources/losses/terminals/lake equilibria and receiver/surface/ownership arrays; ordered graph and spatial audits; physical inventory records; canonical partition transfers/accounting/ledgers; and the selected regional contract.

The current raw observations are in `characterization/final-current-source/global-regional-state-fingerprints.txt`; complete JUnit XML is in `characterization/final-current-source/TEST-com.dungeonMaster.terrainresearch.HydrologyStateDifferentialCharacterizationTest.xml`. The test comparison is also included in the complete final suite snapshot. The byte-level schema inputs match the baseline fixture in the test.

## Scope limits

These are component fingerprints of final published states, not full per-cell archival exports. The test does not directly retain an earlier `ConservativeHydrologyResultV1` while generating later worlds, and it does not independently freeze every basin preparation array. Those publication and per-stage properties remain `NOT_PROVEN` or `PARTIAL` in [global-characterization-matrix.md](global-characterization-matrix.md). Baseline equality establishes structural equivalence for this bounded corpus, not universal physical correctness.
