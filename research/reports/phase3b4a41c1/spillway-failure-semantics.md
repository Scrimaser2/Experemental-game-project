# Spillway feedback failure semantics

Source under test: `RegionalLakeSpillwayFeedback.kt`. Tests exercise `RegionalLakeSpillwayFeedback.apply`, construct the real graph/input state, and observe returned drainage, maps and terminal state. Production hydrology policy and diagnostics are unchanged.

## Numeric boundaries

The coordinator calculates measured outflow as routed accumulation + local lake terms + accounting import. The existing failure rules remain: non-finite measured values fail; values strictly below `-1e-6` fail; absolute mismatch strictly above `1.0` fails; positive imports require measured outflow strictly above `1e-9`.

The direct test drives NaN, positive and negative infinity, `-1.0001e-6`, exact `-1e-6`, `-5e-7`, zero, exact `1e-9`, `Math.nextUp(1e-9)`, exact 1.0 balance difference, and a difference above 1.0 through the coordinator input. It asserts exact non-finite/balance diagnostics where fixed, the pre-balance terminal observation, and import/outflow/outlet mutations. It observes no new import for failed, zero or threshold-equal cases.

## Source ownership and eligibility

A balanced measured outflow to local child 1 with parents 2 and 0 expected elsewhere reaches the ownership conflict after the terminal observation. The sorted diagnostic is `[0, 2]`; failed-lake import and outflow are absent; pre-existing unrelated imported/outflow/outlet maps are unchanged. A compatible source-destination control records the expected import and outflow.

Missing, ambiguous, unsupported-node, invalid-parent, foreign-owner and invalid parent-to-child mapping cases all skip the measured overflow without terminal/import/outflow mutation or an extra resolver call. An accounting transfer contributes to the measured balance. The coordinator fixtures intentionally have no local lake terms, so the asserted balance is formed from routed inflow plus accounting import.

## Conditional additional drainage

The narrow `RegionalLakeFeedbackDrainageResolver` seam defaults to a single production adapter that forwards the unchanged inputs to `RegionalDrainageResolver.resolve` with the original threshold, `1.0` parameter and conditioning budget. The spy delegates to that production adapter; it records calls and copies only the mutable import map for observation.

| Case | Additional calls |
|---|---:|
| Base status not `PASS` | 0 |
| No overflow edge | 0 |
| Valid zero-volume overflow | 0 |
| One positive import | 1 |
| Multiple positive imports | 1 |
| Balance failure without successful imports | 0 |
| Ownership conflict | 0 |
| Successful lake then conflict | 0 |
| Initial conflict with positive imports | 0 |

For successful one- and multi-lake imports, the test verifies the full forwarded dimensions, terminal/fixed routing state, imported map, elevation/runoff arrays, zone anchors, expected-terminal array and thresholds. It also checks that the returned drainage object is the resolver result.

## Sorted partial mutation

The input map inserts `z` before `a`; actual processing remains sorted by logical ID. Success→failure retains `a`'s import/outflow/outlet and both terminal observations while `z` contributes no invalid volume. Failure→success still processes `z` and retains `a`'s conflict. Two failing lakes show the existing later ownership conflict overwrites the earlier balance message. Two successful lakes sharing child 2 accumulate against the existing imported amount and trigger exactly one additional drainage operation.

No rollback, short-circuit or diagnostic-order change was introduced.
