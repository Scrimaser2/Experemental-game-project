# Boundary Validation

## Measured contract

- Neighbor chunks in seed 24301 region (10,19) share the exact absolute edge coordinate and original/conditioned values.
- Four chunks agree at the common corner.
- The actual region boundary at x=176000 m was queried on both sides. The west region (10,19) is `PASS`; the east region (11,19) is `UNSATISFIED_CONSTRAINTS`. Both chunks return matching samples at the shared coordinate because canonical half-open ownership assigns that coordinate to the east region.
- There are no common river crossing IDs for this selected region pair.

## Qualification

Coordinate and sample agreement is verified. Physical source seam compatibility is **not qualified**: the east source is unsatisfied, and a shared-coordinate lookup cannot establish the independent west/east source seam. No seam repair or smoothing was applied. See `metrics/boundary-validation.csv` and `metrics/acceptance-results.csv`.
