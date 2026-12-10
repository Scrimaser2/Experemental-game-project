# Shoreline orchestration evidence

`RegionalLakeShorelineConstruction` coordinates existing kernels for wet-subcell assignment, contour rasterization, initial submerged-bed reconciliation, and connected terrain-threshold flood measurement. `RegionalLakeBathymetryReconciliation` performs the later wet/dry audit and repeats the independent flood measurement on reconciled terrain.

The authoritative fractional footprint and water surface remain inputs. The stage does not replace or reinterpret their algorithms. The lake-free input returns an empty result without allocating the fine terrain grid in preparation.

## Executed evidence

- A synthetic fractional case asserts 16 candidate cells, wet coverage of 8 cells, 31,250 m² flooded area matching the authoritative footprint, and a separate flood-measurement result.
- The production seed 24301 lake-bearing region `(9,14)` completes with the same seven-component field hashes on baseline and candidate.
- Existing `RegionalLakeContractTest` covers fractional coverage, canonical closed contour geometry, distinct components, narrow dry barriers, and independent terrain flood semantics.
- Direct qualification evidence preserves the first missing-shoreline diagnostic.

The aggregate field fingerprint does not isolate every contour vertex or shoreline metric. Full LK21 area-error boundary and partial-edge lake geometry remain partial/not run as shown in the matrix.
