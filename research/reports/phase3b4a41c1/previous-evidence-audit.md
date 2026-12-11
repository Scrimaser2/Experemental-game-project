# Previous evidence audit

## Previous verdict and scope

The prior phase verdict remains `PHASE_3B4A41C_REGIONAL_LAKE_ORCHESTRATION_PARTIALLY_ACCEPTED`. Its bounded observations are historical; they are not reported as newly executed here.

The previous acceptance matrix records 22 `PASS`, 2 `PASS (bounded)`, 5 `PARTIAL`, and 3 `NOT_RUN` categories. It specifically left LK13, LK15 and LK17 unrun, LK02/LK03/LK21/LK27/LK30 partial, and LK16 without an invocation counter. The separate characterization matrix identifies the exact direct component and fixture limitations. Those source files were reviewed before new tests were added.

## XML and test inventory

The previous compact archive manifest reports 152 tests in 20 XML files: ordinary Core 9, Core researchTest 84, Rendering 29, and Desktop 30. The current repository's retained ordinary Core XML is only `RegionalLakeOrchestrationTest` with 9 cases. The report separately says a focused `RegionalTerrainGeneratorTest` run passed 11 tests, but its XML is absent from the compact package.

This establishes that the archived ordinary Core XML set is incomplete relative to the previously established 221-test Core suite. It does not establish whether the complete task ran and its XML was later replaced, whether filtering was active in that execution, or whether the evidence collector omitted reports. No complete prior execution log is present here to distinguish those explanations. This phase therefore runs and preserves a fresh unfiltered suite.

## Existing evidence that will be reused without relabeling

- 175 validated prior payload files and 42 baseline/candidate component hashes across RG01, RG04 and RG05 are recorded in the previous manifest.
- RG05 remains `UNSATISFIED_CONSTRAINTS` with the recorded aggregate digest; this remains a restricted outcome, not lake qualification.
- RG06's existing focused fingerprint is `087bcf9baf2467b63d7f8d83fc901b36ddb2585b80e14eceb7a6f7eb23585b3b`.
- RG07's established crossing IDs are `raster:22495:22321#crossing:0` and `raster:22495:22321#crossing:1`; its prior focused fingerprint is `d86ef80144cd3b208fca4f6fedfcb745c11811fa687d5bb15ae89ac7b48ad84b`.
- Historical routing performance remains `BLOCKED_REPEATABILITY`, with the owner-approved deferral to Phase 3B.4a.6. Current lake performance remains `NOT_PROVEN` until this phase's bounded findings are recorded.

The new RG01–RG07 execution uses the established `regional-physical-state-v2` component schema in both `uncached` and `shared-contracts` modes. Its outputs are compared only after the same harness has run against the exact pre-extraction baseline and final candidate revision.
