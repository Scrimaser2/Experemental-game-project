# RT01–RT18 characterization matrix

| ID | Behavior | Evidence | Outcome |
|---|---|---|---|
| RT01 | Conflict-free deterministic search | `RegionalConflictAwarePathSearchTest.search preserves the deterministic conflict free corridor` | PASS, direct |
| RT02 | Blocked downstream corridor rejected | `... rejects a corridor blocked by an existing downstream edge` | PASS, direct |
| RT03 | Typed adaptive connector/local fine path and crossing identity | Direct typed adaptive route and generator case | PASS |
| RT04 | Adaptive coarse/fine transition path | Direct adaptive routing plus integrated adaptive region | PASS |
| RT05 | Compatible mandatory edge reused/extended | `RegionalRouteEmbeddingTest.route application preserves and extends a compatible mandatory edge`; generator reuse case | PASS |
| RT06 | Incompatible mandatory edge preserved on failure | `RegionalRouteEmbeddingTest.route application leaves an incompatible mandatory edge unchanged on failure` | PASS |
| RT07 | Entry relocation preserves volume and canonical owner | `RegionalTransitPortRelocatorTest.successful entry relocation preserves the imported volume and canonical port owner` | PASS |
| RT08 | Failed relocation leaves mapping and volume unchanged | `RegionalTransitPortRelocatorTest.failed relocation leaves routing assignment and imported volume unchanged` | PASS |
| RT09 | Mandatory edge/destination remain exact | RT05 exact edge assertion and integrated compatible-corridor case | PASS |
| RT10 | Expected terminal reconciliation/retirement | `RegionalRoutingWorkspaceTest.parent terminal relocation retargets assignments and retires the old endpoint`; repair entry integration | PASS |
| RT11 | Parent and collapsed-anchor embedding | Parent receiver, collapsed-anchor, and incompatible-parent route tests | PASS, direct |
| RT12 | Repair convergence | `RegionalDrainageRepairCoordinatorTest.repair converges after transferring the mismatched source to its expected terminal` | PASS |
| RT13 | Entry guards and exhaustion | No-parent, inactive terminal, minimum/over-runoff guards and exact 16 attempts/no 17th | PASS |
| RT14 | Failure and partial mutation | Route failure/no transfer, wrong target/no transfer, later drainage failure preserves prior partial mutation | PASS |
| RT15 | Lake-dependent route/reconciliation | Lake threshold/footprint generator test and spillway path | PASS, integrated |
| RT16 | Adjacent canonical transfer identity | Seed 285101 generator case + RG07/request-order evidence; `raster:22495:22321` | PASS |
| RT17 | Equal-cost deterministic route | `RegionalConflictAwarePathSearchTest.search uses the stable cell order for equal cost corridors`; exact `[0,1,5]` repeated | PASS, direct |
| RT18 | Request order, repeat/cache mode, result stability | Dedicated order harness, benchmark fingerprints, retained snapshot fingerprints | PASS; these checks remain distinct |

No RT category is marked NOT_APPLICABLE. Full test source and assertions are included under `tests/`.
