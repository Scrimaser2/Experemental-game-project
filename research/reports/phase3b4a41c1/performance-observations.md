# Performance observations

## Status

`Current lake performance: NOT_PROVEN`.

No controlled lake timing, allocation or throughput qualification was run. The updated deterministic RG01–RG07 runner's JUnit method duration was 89.085 s on the baseline and 112.681 s on the candidate in the focused differential executions. Its candidate method duration was 80.620 s when repeated within the final unfiltered suite. These are isolated corpus runs without a controlled warm-up/repetition protocol; none establishes a performance change. The method also includes fixture preparation and fingerprinting.

## Work and ownership observations

- The empty-footprint preparation branch makes zero terrain sampling calls and retains an empty overlay array; no 65,536-value overlay is allocated for the tested 64×64 lake-free region.
- The production sampler seam delegates to the original terrain kernel and does not create per-sample objects or buffers. It adds a virtual call in the fine-grid sample loop; the resulting timing impact is not measured.
- Conditional spillway feedback makes one additional drainage call for positive imports and zero for the seven ineligible/failure cases in the required nine-case matrix. Several successful positive imports still cause exactly one call.
- No production physical formula, array copy, graph pass, bathymetry pass or retry count was added by this phase.

The exact extraction/candidate timings are retained in the two differential XML files; they are deliberately not labeled as a performance gate.

## Historical status

`PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE` and `PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY` remain unchanged. The owner-approved deferral applies to historical regional routing performance through Phase 3B.4a.6; it is not an approval to defer current lake performance.

## Owner decision proposal

For consolidated lake-phase acceptance, the owner can either authorize deferring the current lake-specific performance qualification to a named later phase, or authorize a bounded matched-source campaign now. This report grants neither approval. Functional contract closure is recorded separately from that decision.
