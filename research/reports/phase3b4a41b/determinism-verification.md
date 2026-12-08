# Determinism verification

- Baseline/candidate: 350/350 per-component hash values equal across RG01–RG05, uncached/shared-contract modes, and samples 0–4.
- Repeated generation: the benchmark compares result fingerprints, conditioned elevation arrays, and downstream arrays across repeated samples; it completed on both revisions.
- Cache-mode equivalence: each benchmark case requires uncached and shared-contract results to match; all mode/sample component hashes also match.
- Canonical identities: the physical ports/connectors and lake network/transfers component hashes are part of the exact comparison; RG05's known aggregate digest remains unchanged.
- Pinned region: `(24301,0,0)` retains the raw-bit test digest.
- Alternate request order: NOT_RUN.
- RG07 adjacent canonical shared feature: NOT_RUN; neighbor generation alone is not treated as an identity check.

The comparison preserves component ordering and uses the existing fingerprint schema. It does not claim that equal qualification status alone proves equivalence.
