# Ownership and Legacy Flow regression

## Retained-state verification (GH25/RP24/RD22 and related suites)

The repaired retained-object assertions from Phase 3B.4a.5/5.1 are preserved
verbatim and pass in the final unfiltered suites (432 tests, 0 failures).
Retained-state verification continues to assert on actual retained objects
after later requests; it was not replaced with rematerialization. Ownership
boundaries relevant to this subphase are additionally enforced statically:
published routing results/snapshot assembly must not reference the mutable
`RegionalRoutingWorkspace` (graph forbidden-class-edge rule retained;
ARCH-009 member-level rule + compiled publication fixture added), and no
published result retains a preparation/routing workspace (unchanged
production code; primitive-buffer ownership untouched).

## Legacy Flow

Production diff in this subphase (exact, `git diff` on production sources):

- `core/src/main/kotlin/com/dungeonMaster/terrain/GameplayTerrainSurface.kt`:
  `TerrainResolutionProfile.PROFILES` wrapped in
  `Collections.unmodifiableMap` (+ import, + explanatory comment). No
  world-generation, hydrology, Legacy effective-graph, legacy flow-policy,
  or lake-accounting logic was touched; arithmetic, traversal, random
  consumption, identities and failure semantics are unchanged (confirmed by
  the byte-identical global/regional differential corpora).

Because no Legacy/world-generation input semantics changed, the expensive
historical cross-revision campaign was **not** repeated, per the bounded
instruction. The prior actual evidence is retained as historical, not
described as a new run:

- `51c863a` vs `b13a292`, three seeds, 32,003,590 bytes of identical
  observations, SHA-256
  `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121`
  (bounded to that corpus; `UNSUPPORTED_TERMINAL` absent there).
- Current Legacy/ownership functional tests re-run and pass within the
  final 432-test suite at this candidate.
- The historical 32 MB corpus is not duplicated into this subphase's
  compact archive; it is referenced by revision and hash.

## Cache-mode, request-order, determinism claims (kept separate)

Baseline/candidate equality (extracted corpora), cache-mode equality
(`uncached` vs `shared-contracts` regional modes), repeated-run determinism,
request-order independence (fresh provider/world contexts), retained-object
stability, and independent physical conservation each remain asserted by
their established suites; all pass. No claim was merged into another.
