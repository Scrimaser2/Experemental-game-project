# Lake qualification model

`RegionalLakeShorelineQualificationEvidence` evaluates only lake footprint/shoreline evidence and returns the existing fractional-footprint validity plus the first shoreline diagnostic. `RegionalQualification` remains the only owner of the overall regional status and precedence.

The extracted evaluator preserves the original sequence:

1. Require a generated shoreline for each footprint in map iteration order.
2. Require an independent terrain-threshold flood measurement.
3. Verify authoritative surface identity and wet terrain below that surface.
4. Reject empty candidate/wet geometry, components, contour, or shoreline length.
5. Reject nonfinite or out-of-bounds segments.
6. Check geometry area discrepancy against the existing shoreline rasterization error bound.
7. Check independent terrain flood area against its own geometric error bound.
8. Reject wet or dry bathymetry audits outside the shared terrain budget or on the wrong side of the water surface.

Diagnostic wording, fixed thresholds, and first-failure selection were transferred without adding a rule engine. The generator still supplies this evidence to `RegionalQualification` and constructs the final message in its existing order. Structural lake status does not imply regional acceptance or physical qualification.
