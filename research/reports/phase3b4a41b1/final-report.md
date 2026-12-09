# Phase 3B.4a.4.1b.1 — Final report

## Verdict

`PHASE_3B4A41B1_REGIONAL_ROUTING_ACCEPTANCE_PARTIALLY_CLOSED`

The routing result boundary, workspace ownership transfer, direct RT01–RT18 evidence, alternate request-order checks and architecture publication rules are implemented and verified. Performance remains inconclusive; this iteration does not qualify the no-regression criterion and does not advance to Phase 3B.4a.4.1c.

## Revision chain

Historical implementation `b0183f0247eba6f4d79bfb5b78b6c65695070eae`; pre-routing baseline A `1cda2f3f971046b155b29a137e386b7f55fd5db5`; extracted production B `225387939ac40d6a95321e5d8b4088a786a26f89`; characterization harness `feef4032479ef2a1088151e2d1c064093618996f`; prior evidence/current task baseline `0d05a524289c668225667f3ff78a42cb65933bc2`; final production source C `08661c4dc1f9e730826fab9a6a65d7560fe43e43`; final characterization source `a6782c22d9a84caac0362c00bd4b283e80c2b007`. The final characterization revision includes a documentation-only correction to the request-order harness comment; executed test logic is unchanged. The later report commit carries this package and AGENTS update; its hash is not embedded in its own checksummed manifest.

## Implementation and ownership

`RegionalRoutingResult` groups route ownership, source state, port state, `RegionalResolvedRoutes`, and `RegionalRoutingEvidence`. It publishes mandatory edges, terminal/anchor/source mappings, resolved ports, inherited/transit path cells, adaptive patches/paths, typed connectors, and search/repair diagnostics. `RegionalRoutingWorkspace.publish` adopts completed arrays and collections then clears workspace roots. Access after publication fails. The generator consumes the aggregate for final diagnostics and snapshot values; the snapshot assembler accepts value groups and has no workspace dependency.

Publication occurs after parent route embedding, typed terminal alignment, base drainage, measured lake-spill imports and any consequent drainage pass, and bounded repair. The workspace remains mutable during those legitimate intermediate stages. Early route conflict returns the established failure result without a successful publication. Existing result/snapshot shape and defensive copy boundary remain in place. Mutable implementation objects are read-only by ownership convention after transfer; they are not made deeply immutable by Kotlin types. Repair diagnostics are captured internally without changing public status/message or qualification.

Direct tests characterize mandatory-edge preservation, parent and collapsed-anchor route embedding, port/terminal relocation, equal-cost path selection, repair eligibility and convergence, exactly 16 attempts, failed-route no-transfer, and established partial mutation when drainage fails after a transfer. See the complete RT matrix and test sources.

## Determinism

The pinned seed 24301 region `(0,0)` digest remains `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd` as asserted by the committed test; the exact value is preserved in the test snapshot. RG05 digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec` and restricted `UNSATISFIED_CONSTRAINTS` status remain unchanged. RG06 edge digest is `087bcf9baf2467b63d7f8d83fc901b36ddb2585b80e14eceb7a6f7eb23585b3b`; RG07 digest is `d86ef80144cd3b208fca4f6fedfcb745c11811fa687d5bb15ae89ac7b48ad84b` with canonical `raster:22495:22321#crossing:0/1` identities.

The established RG01–RG05 baseline/extracted comparison matched 350/350 component hashes. Each counterbalanced A/B/C block contains 700 keyed field hashes per run, with zero A/B, B/C or A/C mismatches. The final C supplemental hashes equal primary C. Forward, reversed and fixed-shuffled orders across three bounded groups match 27/27 region/order keys across A/B/C. Each order has fresh provider/world context; within an order requests share the provider and cache hits are zero. The test re-fingerprints previously published snapshots after subsequent generation and finds no change.

## Complexity and performance

Prior accepted report: generator 2,425 physical lines before extraction to 1,272 after; `generate` Detekt LOC 1,483→957, cognitive complexity 1,123→296, cyclomatic complexity 787→303. Current controlled task baseline/final: 1,272→1,280 physical lines; generate LOC 957→963 while cyclomatic 303 and cognitive 296 remain unchanged. The small LOC increase is publication/diagnostic glue and remains the inherited long method finding. The regionalstage package contains 24 source files, 2,934 physical lines, and four Detekt findings, all four in the existing `ConflictAwareRegionalRouter`. This package scope includes adjacent stages and is not a routing-only complexity score. Summed per-function scores would not be a valid metric; the per-file inventory and complete source are packaged for direct review.

Three counterbalanced blocks compare A/B/C across five scenarios and both `uncached`/`shared-contracts` modes. Each run uses five warmups and ten measured samples per case/mode; stage timing is disabled in primary runs; all 110 bounded rows are retained without truncation. Median C/A ratios across blocks range 0.94–1.55 adaptive shared and 0.91–1.86 adaptive uncached; extreme increases are isolated block outliers. Most other median pairs stay within about 8% of baseline. A supplemental final-C run improves adaptive medians versus C block 3 by 35.7% shared and 44.2% uncached, but lacks A/B controls and does not establish a cause.

JFR profiles show the same leading CPU/allocation sites across revisions; the result handoff is not a top hotspot. Measured route embedding is about 2.6–5.2 ms against 180–338 ms total calls. The x86_64 JDK 21 process ran under translation on an ARM64 Mac. Scheduler/GC/translation explanations remain hypotheses. Performance is `INCONCLUSIVE`, not PASS.

## Verification

- Core: 221 tests, 0 failures/errors/skips across 33 XML suites.
- Rendering: 29/29 pass; LWJGL desktop: 30/30 pass.
- Research test task succeeded with no configured test suites.
- Android debug Kotlin compilation passed with an Android SDK XML v4/tooling-v3 compatibility warning.
- `architectureCheck` passed: 75 regional-generation JVM classes discovered, 671 compiled classes analyzed; all four negative fixtures detected.
- `:core:detektMain` has 126 inherited findings; full core Detekt has 272. Normalized baseline/current identities: 0 new, 0 removed. `check` fails because of these inherited findings; it is reported as FAIL rather than hidden.

## Remaining debt

The only principal routing-specific acceptance blocker is unexplained performance variance. Repeat with native pinned JDK/host and correlate scheduler and GC behavior before claiming no regression. RG05 remains physically restricted. Lake spillway, lake-dependent drainage and shoreline coordination remain in the generator and are deferred. Continue with targeted performance qualification; do not begin 3B.4a.4.1c yet.
