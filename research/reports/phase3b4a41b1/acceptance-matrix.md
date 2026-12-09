# Acceptance matrix

| Criterion | Status | Evidence |
|---|---|---|
| Exact task baseline, commit lineage and historical evidence preserved | PASS | `baseline-revisions.md`; detached A/B worktrees retained. |
| Unrelated user modifications preserved | PASS | Untracked prior report copy excluded and untouched. |
| Production scope and prior physical semantics preserved | PASS | Production checkpoint `08661c4`; no unsupported geography promoted. |
| Authoritative aggregate routing result | PASS | `RegionalRoutingResult` groups final routes, ownership, ports and evidence. |
| Generator final consumers migrated | PASS | Consumers after publication read `routingResult`; workspace is not passed to assembler. |
| No workspace-backed result façade | PASS | Result contains grouped completed values, not a workspace reference; architecture rule verifies. |
| Interleaved route/lake/drainage order preserved | PASS | Lifecycle report records exact order; publish follows spillway re-drain and repair. |
| Early failed routing publication semantics | PASS | Conflict returns existing failed regional result, with no successful aggregate. |
| Actual field alias inventory and ownership | PASS | Source-derived matrix lists each field group, creator, mutation lifetime and copy/transfer. |
| Coordinated multi-field mutations | PASS | Port and parent terminal operations; direct invariant tests. |
| Efficient transfer/copy boundary | PASS | Adopted identity asserted; no added complete-array copy; existing snapshot copy retained. |
| Retained published result stability | PASS | Request-order test fingerprints old snapshots after subsequent generation. |
| RT01–RT18 mapped individually | PASS | See `routing-characterization-matrix.md`; no N/A omissions. |
| Parent/collapsed embedding and mandatory edge mutation | PASS | Direct compatible/incompatible, parent, collapsed-anchor tests. |
| Repair entry, convergence, exhaustion and partial failure semantics | PASS | Eligibility guards, convergence, exactly 16/no 17th, failure and partial-mutation tests. |
| Pinned digest and RG05 restriction | PASS | Full digest assertion in test; RG05 unchanged restricted status/digest. |
| Baseline/candidate field comparisons | PASS | RG01–RG05 350/350; A/B/C 700 hashes/run/block with no mismatch. |
| Repeated generation and cache-mode equality | PASS | Benchmark fingerprint checks. |
| Forward/reversed/fixed-shuffled order | PASS | 27/27 region/order keys, fresh provider per order, zero cache hits. |
| RG06 edge and RG07 adjacent canonical identities | PASS | Exact focused digests and transfer/crossing IDs retained. |
| Controlled A/B/C performance comparison | PASS | Three counterbalanced blocks; full samples and summaries retained. |
| RG05/large adaptive outlier mechanism resolved | PARTIAL | RG05 deterioration not reproduced consistently; adaptive block outliers remain unexplained. |
| No significant unexplained performance regression | PARTIAL | Most medians near parity; individual >20% outliers remain and root cause is unknown. |
| Publication allocation overhead qualified | PARTIAL | No top JFR hotspot; stable allocations supplemental vs C3; native controlled isolation not proven. |
| Scoped architecture verification and negative fixtures | PASS | `architectureCheck`; 75 classes; four fixture categories detected. |
| New orchestration Detekt findings | PASS | 0 new normalized identities; 272 inherited total. |
| Core/rendering/desktop tests | PASS | 221/221, 29/29, 30/30. |
| Research test task | PASS | Task succeeds; no configured suites. |
| Android debug Kotlin compile | PASS | Success; SDK XML compatibility warning. |
| Repository `check` | FAIL | Inherited `:core:detekt` 272 findings; no new identities. |
| Compact external review ZIP and standalone exports | PASS | Validated separately before final handoff; report commit follows. |
| Advance to Phase 3B.4a.4.1c | NOT_RUN | Deferred until unresolved performance blocker closes. |

**Final verdict:** `PHASE_3B4A41B1_REGIONAL_ROUTING_ACCEPTANCE_PARTIALLY_CLOSED`. The two performance partials are acceptance blockers. Inherited repository Detekt debt remains separately disclosed.
