# Acceptance matrix

| Criterion | Outcome | Evidence / limitation |
|---|---|---|
| Reproducible phase baseline and committed implementation | PASS | Baseline `1cda2f3`; implementation `225387939ac40d6a95321e5d8b4088a786a26f89`. |
| Preserve pinned `(24301,0,0)` digest | PASS | Test asserts `8c543d98…dc7bcd`. |
| Routing-specific baseline evidence and old/new comparison | PASS for RG01–RG05; focused PASS for RG06/RG07 | Seven component hashes × 50 executions per revision, 350 exact values for RG01–RG05. RG06/RG07 use separate routing fingerprints captured on both revisions. |
| Conflict-aware search extracted | PASS | `RegionalConflictAwarePathSearch`; exact route tests remain in generator suite. |
| Ordinary and typed adaptive transit extracted | PASS | `RegionalAdaptiveTransitResolver`, `RegionalTypedTransitResolver`; seed 285101 routing regression passed. |
| Route embedding and incoming typed fallback extracted | PASS | `RegionalRouteEmbedder`, `RegionalIncomingPortConnector`. |
| Transit port relocation extracted | PASS | `RegionalTransitPortRelocator`; success and no-mutation failure tests pass. |
| Parent route embedding and collapsed-anchor routing extracted | PASS | `RegionalParentRouteEmbedder`, `RegionalCollapsedAnchorEmbedder`. |
| Terminal reconciliation and drainage repair extracted | PASS | `RegionalResolvedTerminalResolver`, `RegionalDrainageRepairCoordinator`; integrated generator suite passes. |
| Bounded authoritative routing workspace and explicit input | PASS | `RegionalRoutingWorkspace` adopts route state; `RegionalRoutingInput` borrows read inputs. |
| Dedicated aggregate routing result contract | PARTIAL | Substage result records exist; generator still publishes workspace-derived values directly to existing snapshot contracts. |
| Exact status, canonical and field equality | PASS for RG01–RG05; focused PASS for RG06/RG07 | 350/350 component hashes equal; RG06/RG07 routing fingerprints match baseline and candidate; RG05 restriction preserved. |
| Repeated generation and cache-mode equivalence | PASS | Benchmark assertions and equal per-sample hashes. |
| Alternate regional request order | NOT_RUN | No reversed-order corpus run. |
| Partial world-edge case RG06 | PASS (focused) | Seed 24301, region (21,0), 56×64 edge grid; matching routing fingerprint on baseline/candidate. |
| Adjacent shared canonical feature case RG07 | PASS (focused) | Seed 285101; adjacent source/destination regions share crossing IDs `raster:22495:22321#crossing:0/1`; transit-region routing fingerprints match. |
| RT01–RT18 complete direct characterization | PARTIAL | Search/reroute, integrated adaptive transit, relocation, workspace and pinned tests pass; repair convergence/exhaustion and several direct mutation cases lack dedicated fixtures. |
| Scoped architecture rules and negative fixtures | PASS | 70 compiled regional-generation classes; research, generator-dependency, and logical-cycle fixtures detected. |
| New orchestration Detekt findings | PASS | No Detekt findings in new orchestration classes. Existing numerical router still has findings. |
| Core/rendering/desktop tests and Android compile | PASS | 203, 29, 30 tests; Android debug compile passed. Baseline and candidate focused generator suites each pass 11/11. |
| Research module test task | PASS / no suites | Task succeeded, with zero suites configured; relevant research regressions in core were included. |
| Repository `check` | FAIL | `:core:detekt` reports 272 repository-existing findings. |
| No unexplained performance regression | NOT_PROVEN | Two five-sample runs disagree; RG05 diagnostic medians rose 35–48% and allocation deltas reversed. |
| Final source and characterization harness committed | PASS | Production `225387939ac40d6a95321e5d8b4088a786a26f89`; test harness `feef4032479ef2a1088151e2d1c064093618996f`. |
| Compact external package | PASS | Source snapshots, report files, and payload hashes are validated; ZIP integrity is verified. |
