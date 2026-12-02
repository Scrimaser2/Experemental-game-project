# Shared Boundary Contract

Chunk boundary descriptors are ordered by side and contain absolute coordinates, original/conditioned samples, per-sample source regions and regional status, visible canonical crossing IDs, and an aggregate component capability. Arrays and nested collections are immutable to consumers.

The exact same world coordinate is generated from integer chunk boundaries on both sides. A canonical sampler guarantees matching values for the same owner/query; this alone does not establish physical source seam compatibility. Case D measured agreement at x=176000 m, but source region (11,19) is `UNSATISFIED_CONSTRAINTS` while (10,19) is `PASS`; no shared river crossing was present. Therefore source seam qualification remains blocked. No averaging, smoothing, or terrain correction was introduced.
