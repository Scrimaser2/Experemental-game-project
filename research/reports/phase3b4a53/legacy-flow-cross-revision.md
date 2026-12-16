# Legacy Flow cross-revision comparison - Phase 3B.4a.5.3

Because Checkpoint B changed world generation and legacy hydrology, the historical
comparison was executed on the actual candidate (not carried forward from the unchanged
entrypoint argument used in 5.2).

Method:

- Reference: `research/reports/phase3b4a51/raw/legacy/legacy-observations-identical-historical-and-candidate.txt.xz`,
  decompressed 32,003,590 bytes, SHA-256
  `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` (verified before use).
- Harness: the exact retained observation-only source
  `research/reports/phase3b4a51/raw/legacy-harness/LegacyCrossRevisionHarnessTest.kt`,
  SHA-256 `c2f68f514f0109d80fe381e4e23f6b1c5bb7d87a67be10e96188d351c5a80451`, copied
  temporarily into `core/src/researchTest` (no adapter was needed: the production APIs it
  observes - `WorldModelGenerator.generate`, `EffectiveHydrologyGraphBuilder.fromLegacy`,
  `EffectiveHydrologyValidator` - are unchanged), executed, then removed (never committed).
- Candidate revisions compared against the identical reference:
  1. after Checkpoint B (`881e5d6` tree): byte-identical (`cmp` clean, same SHA-256, same size);
     compressed candidate retained at `raw/checkpoint-b/legacy/`.
  2. final production revision (Checkpoint H, code at `d1dab3b`): byte-identical
     (`cmp` clean after re-decompression, SHA-256
     `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121`, 32,003,590 bytes);
     compressed candidate retained at `raw/final/legacy/`.

Coverage: all three seeds (24301, 285101, 229668), world 175, default config; full world
digest, nodes/edges/sources/losses/terminals/equilibria/flooded/ownership/receivers/
conditioned elevations/spillways, audit balances and spatial validation - complete observed
bytes compared, not aggregate counts. `UNSUPPORTED_TERMINAL` does not occur in the three-seed
corpus (pre-existing limitation, unchanged); no Legacy-vs-Conservative equality is claimed.
