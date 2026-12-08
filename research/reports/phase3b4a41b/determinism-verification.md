# Determinism verification

- Baseline/candidate: 350/350 per-component hash values equal across RG01–RG05, uncached/shared-contract modes, and samples 0–4.
- Repeated generation: the benchmark compares result fingerprints, conditioned elevation arrays, and downstream arrays across repeated samples; it completed on both revisions.
- Cache-mode equivalence: each benchmark case requires uncached and shared-contract results to match; all mode/sample component hashes also match.
- Canonical identities: the physical ports/connectors and lake network/transfers component hashes are part of the exact comparison; RG05's known aggregate digest remains unchanged.
- Pinned region: `(24301,0,0)` retains the raw-bit test digest.
- Alternate request order: NOT_RUN.
- RG06 partial-edge focused fingerprint: `087bcf9baf2467b63d7f8d83fc901b36ddb2585b80e14eceb7a6f7eb23585b3b` on both revisions.
- RG07 adjacent canonical crossings: both revisions expose `raster:22495:22321#crossing:0` and `#crossing:1`; transit-region focused fingerprint is `d86ef80144cd3b208fca4f6fedfcb745c11811fa687d5bb15ae89ac7b48ad84b` on both.
- These are focused fingerprints outside the seven-component benchmark schema. Alternate regional request order remains NOT_RUN.

The comparison preserves component ordering and uses the existing fingerprint schema. It does not claim that equal qualification status alone proves equivalence.
