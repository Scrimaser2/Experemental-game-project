# Remaining debt and blockers

- RG06 and RG07 have focused baseline/candidate routing fingerprints and pass on both revisions; they are not part of the seven-component benchmark schema used for the 350 RG01–RG05 comparisons.
- Alternate request order is not run.
- RT01–RT18 coverage is incomplete as a direct synthetic suite. Integrated generator tests exercise search, rerouting, adaptive source/transit separation, and the pinned case; explicit tests cover workspace relocation and successful/failed transit-port relocation. Parent embedding and drainage repair convergence/exhaustion need direct tests.
- There is no aggregate `RegionalRoutingResult`; staged result records feed existing snapshot contracts while the generator reads workspace outputs.
- `RegionalTerrainGenerator.generate` remains large because lake/shoreline processing, validation, and snapshot wiring were outside the main extraction target. `constrainedPath` remains a test-facing helper on the generator.
- The final `./gradlew check` reaches architecture verification, then fails at `:core:detekt` with 272 full-core findings. The extracted orchestration adds no findings, while the existing numerical path kernel and generator complexity remain.
- RG05 performance results are unresolved: second diagnostic medians show +35–48% time and +6–12% allocations; first summary medians show +5–21% time but lower allocations. The five-sample runs were not interleaved and stage timing does not explain the difference.

The next recommended follow-up is **Phase 3B.4a.4.1c — Regional Lake, Spillway and Shoreline Orchestration Decomposition**, because those orchestration blocks still occupy much of `generate`. Do not start that follow-up or global hydrology work in this phase.
