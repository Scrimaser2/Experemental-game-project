# Determinism and order verification

| Property | Actual evidence | Outcome |
|---|---|---|
| Baseline versus candidate global fields | `HydrologyStateDifferentialCharacterizationTest`, three seeds × six fingerprint schemas | PASS, 18/18 exact |
| Baseline versus candidate regional outputs | RG01-PIN through RG07, 163 observations | PASS; pinned statuses and IDs unchanged |
| Uncached versus shared contracts | Every RG request in both modes | PASS, exact component-map equality |
| Regional request-order independence | `RegionalRequestOrderVerificationTest`: forward/reverse/fixed shuffle, fresh provider/world context per order, seeds 24301/285101/229668 | PASS for tested regions |
| Retained regional result stability | Same request-order test fingerprints each retained snapshot after subsequent requests | PASS |
| Region enumeration independence | `ConservativeRegionPartitionerTest`, forward/reverse/seeded shuffled region order; canonical hash comparison | PASS for fixture |
| Repeated same-request generation | Not separately reported as an independent property by the current final harness | PARTIAL |
| Retained global result stability | No test retains global conservative/effective/partition outputs through later world/graph/contract calls | NOT_PROVEN |

These properties are deliberately reported separately. An exact cross-revision fingerprint is not repeated-run evidence; cache equivalence is not request-order evidence; and regional retained-snapshot stability does not establish global partition stability.
