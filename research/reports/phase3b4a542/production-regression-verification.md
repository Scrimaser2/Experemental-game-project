# Production regression verification

Production source is unchanged (protected trees in `scope-and-protected-source-inventory.md`),
so the characterization values below are exact pins, not new scientific campaigns.

| Contract | Expected | Verification | Status |
|---|---|---|---|
| Global ordered 18 `HYDROLOGY_STATE` lines | `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41` | `HydrologyStateDifferentialCharacterizationTest` executed in the fresh `:core:researchTest` run (1/1 PASS) | CURRENT_EXECUTED |
| Regional ordered 163 lines | `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af` | `RegionalLakeDifferentialCharacterizationTest` executed in the fresh `:core:researchTest` run (1/1 PASS) | CURRENT_EXECUTED |
| RG01-PIN | `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` | `RegionalTerrainGeneratorTest` executed in the fresh `:core:test` run (11/11 PASS, digest asserted) | CURRENT_EXECUTED |
| RG05 | `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec` | Same suite; `UNSATISFIED_CONSTRAINTS` retained, not normalized to PASS | CURRENT_EXECUTED |
| Retained historical Legacy payload | 32,003,590 bytes / `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` | `xz -dc research/reports/phase3b4a51/raw/legacy/legacy-observations-identical-historical-and-candidate.txt.xz \| wc -c` and `\| shasum -a 256` | CARRIED (retained artifact re-verified by decompression) |
| Retained Legacy harness source | `c2f68f514f0109d80fe381e4e23f6b1c5bb7d87a67be10e96188d351c5a80451` | `shasum -a 256 LegacyCrossRevisionHarnessTest.kt` | CARRIED (source hash verified) |
| Current Legacy tests | `LegacyFlowCompatibilityTest` 2/2, `GlobalHydrologyRetainedContractTest` 4/4 | Fresh `:core:test` run | CURRENT_EXECUTED |
| Headless default pin | `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1` | `:core:headlessRuntimeQualification` in the clean-worktree `architectureCheck` (EXIT 0): pin reproduced in a separate graphics-free JVM; wrong-fingerprint, forbidden-graphics, neutral Android/research/test-archive and unreadable-archive controls detected; permitted neutral archive accepted | CURRENT_EXECUTED |

Notes:

- The Legacy historical verification is not a fresh cross-revision execution. The full Legacy
  cross-revision campaign stays deferred to 5.4.3; the old receipt is not relabelled.
- `UNSUPPORTED_TERMINAL` remains absent from the corpus; no universal Legacy-vs-conservative
  equality is asserted.
- Performance statuses are unchanged: `BLOCKED_REPEATABILITY`, `NOT_PROVEN`,
  `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`.
