# Legacy flow regression

- Historical reference `51c863a` and previous 5.3 candidate outputs are retained as
  `legacy-observations-identical-historical-and-candidate.txt.xz`.
- Decompressed actual size: 32,003,590 bytes; SHA-256
  `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` on both sides
  (protected value verified by decompressing the retained artifact, not by reading the old report).
- Observation-only harness SHA: `c2f68f514f0109d80fe381e4e23f6b1c5bb7d87a67be10e96188d351c5a80451`
  (verified on the retained harness source).
- Current Legacy tests executed in `:core:test`: `LegacyFlowCompatibilityTest` 2/2 PASS,
  `GlobalHydrologyRetainedContractTest` 4/4 PASS.
- Production/generation source is unchanged by this continuation (protected diff empty), so the
  historical evidence is carried honestly; a new cross-revision re-run is deferred to `.5.4.3`
  (not executed, not claimed).
- `UNSUPPORTED_TERMINAL` remains absent from the corpus; no Legacy vs conservative equality is asserted.
