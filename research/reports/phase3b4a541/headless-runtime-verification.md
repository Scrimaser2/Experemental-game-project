# Headless runtime verification

`:core:headlessRuntimeQualification` executed as a separate JVM task in the clean gate worktree.

- Default: seed 24301, size 175, region 0,0, 16,000 m, 250 m.
- `HEADLESS_PINNED_DEFAULT=seed=24301|size=175|status=PASS`.
- Result identity: 51 lakes, 1,229 lake owners, 12,338 nodes, 11,989 edges, 347 terminals,
  484 regions, partition `7ebc169c...`, contract `1c6782d7...`, region 0,0 PASS, 4,096 region cells.
- Fingerprint: `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1` - matches the
  protected pin exactly.
- Negative controls executed and detected: wrong pinned fingerprint, forbidden graphics
  classpath entry, neutral-named Android archive, neutral-named research archive, neutral-named
  test archive, unreadable archive. The permitted neutral archive control was accepted.

No pin was changed and no verification-only code was added to production.
