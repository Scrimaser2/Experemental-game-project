# Phase 3B.1 Acceptance Matrix

| Scenario | Status | Evidence / limitation |
|---|---|---|
| A Initial activation, real seed 24301 | PARTIAL | One 250 m chunk activates asynchronously from region (10,19); a complete 25-chunk initial footprint was not measured. |
| B Normal movement and overlap | PASS | Deterministic fake source moved among chunks; shared interests deduplicated and inactive chunks entered cache. |
| C Regional boundary | RESTRICTED | Streaming source preserves region status; known pair (10,19)/(11,19) has canonical coordinate/sample agreement, but east source is unsatisfied. Physical seam not qualified. |
| D Rapid reversal | PARTIAL | Obsolete running completion is discarded and never activated; full movement/reversal trace was not executed. |
| E Teleport | NOT_RUN | Replacement interest mechanics exist, but teleport recovery timing was not measured. |
| F Multiple interests | PASS | Two overlapping consumers share the candidate set; removing one retains the other consumer's requirement. |
| G Cache eviction and return | PASS, synthetic | One-entry LRU evicts; deterministic fake fingerprint matches after regeneration. Equivalent real provider content after L2 eviction was not measured. |
| H Unsupported territory | PARTIAL | Synthetic unsatisfied snapshot remains `RESTRICTED`; real streaming of inherited lake/unsatisfied territory was not executed. |
| I Failure and shutdown | PARTIAL | Controlled generation failure is explicit and not retried per frame; slow worker shutdown/leak test not run. |
| J World edge | PASS | Upper-right fixture clips to four active chunks and issues no out-of-world request. |
| Case C adaptive runtime | ACCEPTED_EXPERIMENTAL_LIMITATION | Runtime contract lacks historical selected dependency closure; source returned zero adaptive inventory. |
| Case D source seam | BLOCKED | No independently supported neighboring pair available in compact current evidence. |

Subsystem verdict: `PHASE_3B1_PARTIALLY_ACCEPTED`. This does not qualify physical geography or claim a playable world.
