# Acceptance matrix

| Criterion | Outcome | Evidence / limitation |
|---|---|---|
| Reproducible phase baseline and committed implementation | PASS | Baseline `1cda2f3`; implementation `225387939ac40d6a95321e5d8b4088a786a26f89`. |
| Preserve pinned `(24301,0,0)` digest | PASS | Test asserts `8c543d98…dc7bcd`. |
| Routing-specific baseline evidence and old/new comparison | PASS for RG01–RG05 | Seven component hashes × 50 executions per revision, 350 exact values; RG06/RG07 omitted. |
| Conflict-aware search extracted | PASS | `RegionalConflictAwarePathSearch`; exact route tests remain in generator suite. |
| Ordinary and typed adaptive transit extracted | PASS | `RegionalAdaptiveTransitResolver`, `RegionalTypedTransitResolver`; seed 285101 routing regression passed. |
| Route embedding and incoming typed fallback extracted | PASS | `RegionalRouteEmbedder`, `RegionalIncomingPortConnector`. |
| Transit port relocation extracted | PASS | `RegionalTransitPortRelocator`; success and no-mutation failure tests pass. |
| Parent route embedding and collapsed-anchor routing extracted | PASS | `RegionalParentRouteEmbedder`, `RegionalCollapsedAnchorEmbedder`. |
| Terminal reconciliation and drainage repair extracted | PASS | `RegionalResolvedTerminalResolver`, `RegionalDrainageRepairCoordinator`; integrated generator suite passes. |
| Bounded authoritative routing workspace and explicit input | PASS | `RegionalRoutingWorkspace` adopts route state; `RegionalRoutingInput` borrows read inputs. |
| Dedicated aggregate routing result contract | PARTIAL | Substage result records exist; generator still publishes workspace-derived values directly to existing snapshot contracts. |
| Exact status, canonical and field equality | PASS for RG01–RG05 | 350/350 hashes equal; RG05 known restriction preserved. |
| Repeated generation and cache-mode equivalence | PASS | Benchmark assertions and equal per-sample hashes. |
| Alternate regional request order | NOT_RUN | No reversed-order corpus run. |
| Partial world-edge case RG06 | NOT_RUN | No bounded verified fixture selected. |
| Adjacent shared canonical feature case RG07 | NOT_RUN | Neighbor was generated; canonical identity consistency was not asserted. |
| RT01–RT18 complete direct characterization | PARTIAL | Search/reroute, integrated adaptive transit, relocation, workspace and pinned tests pass; repair convergence/exhaustion and several direct mutation cases lack dedicated fixtures. |
| Scoped architecture rules and negative fixtures | PASS | 70 compiled regional-generation classes; research, generator-dependency, and logical-cycle fixtures detected. |
| New orchestration Detekt findings | PASS | No Detekt findings in new orchestration classes. Existing numerical router still has findings. |
| Core/rendering/desktop tests and Android compile | PASS | 202, 29, 30 tests; Android debug compile passed. |
| Research module test task | PASS / no suites | Task succeeded, with zero suites configured; relevant research regressions in core were included. |
| Repository `check` | FAIL | `:core:detekt` reports 272 repository-existing findings. |
| No unexplained performance regression | NOT_PROVEN | Two five-sample runs disagree; RG05 diagnostic medians rose 35–48% and allocation deltas reversed. |
| Final source committed | PASS | Candidate source commit `2253879`. |
| Compact external package | PASS | Source snapshots, report files, and payload hashes are validated; ZIP integrity is verified. |
