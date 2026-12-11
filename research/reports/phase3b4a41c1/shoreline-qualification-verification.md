# Shoreline qualification and bathymetry evidence

`RegionalLakeShorelineQualificationEvidenceTest` invokes the production qualifier with the production rasterizer and terrain flood measurer. It keeps selected wet-subcell coverage separate from the independent terrain-threshold flood measurement.

The geometric area case passes at equality, inside the existing rasterization error bound, and at its boundary; it fails just beyond the existing bound. A separately measured terrain flood fails when geometry still matches the authoritative area, and when both fail the geometric diagnostic remains first.

The ordered diagnostic tests cover missing shoreline, missing independent measurement, missing or incorrect authoritative surface, wet terrain above the surface, empty footprint/contour, non-finite and out-of-region segments, geometry discrepancy, independent flood discrepancy and invalid wet/dry bathymetry audit. Assertions match the existing first-failure strings and order.

`RegionalLakeBathymetryReconciliationTest` supplements the reused 50 m + 40.01 m historical test. It verifies magnitude handling for negative hydrological correction, exact exhaustion of the shared 100 m budget, a dry reconciliation that exhausts the remaining budget yet leaves terrain below the surface and fails the audit, and the exact `1e-12` no-op threshold plus the next representable value. No budget or threshold changed.
