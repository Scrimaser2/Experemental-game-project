# Lake preparation and integration contracts

| Contract | Input invariant | Output/failure behavior | Evidence |
|---|---|---|---|
| Geometry preparation | Only authoritative positive-area, positive-fraction lake inventory participates | Keeps one logical identity per footprint; allocates no 4x terrain array for lake-free regions | Direct empty-grid check; integrated lake fixture |
| Terminal preparation | Parent mapping is processed in sorted order and filtered to owned cells | Same lake may map multiple parents to one coarse child; different lake IDs collide before terminal-set mutation | Direct same-ID/collision test |
| Cascade indexing | Canonical raster transfer IDs identify physical edges | Stores first/final crossing indexes; duplicate authoritative claims throw | Direct index and duplicate tests |
| External spillway import | Outlet parent must be locally owned | Couples imported volume, terminal membership, expected volume, and lake inflow/outflow; local lake terminal is skipped | Direct success, skip, and rejection tests |
| Crossing attribution | Physical crossing supports authoritative cascade volume within existing 1 m³/year allowance | Records canonical `#crossing:0` attribution; incompatible excess throws | Direct volume-boundary test |
| Routing destinations | Lake and cascade ownership established before routing workspace construction | First authoritative crossing controls lake destination fields | Direct route-array/map assertions |
| Measured overflow | Drainage already includes base local source accumulation | Rejects invalid balances and incompatible destinations using existing conflict path; accepted import may trigger second drainage | Controlled direct feedback tests; see LK13/LK15 gaps |
| Shoreline construction | Footprints and surfaces are authoritative; hydrology corrections already available | Returns selected wet geometry, rasterized contour, initial bed and independent flood measure | Direct synthetic and real integration evidence |
| Bathymetry | Conditioned terrain and configured max displacement are supplied | Wet/dry correction uses the remaining shared budget; final flood measure is independent of fractional allocation | Direct under/over-budget and dry skip tests |
| Water accounting | Imported lake transfers, terminal flows and cascade-port flows are distinguishable | Removes logical duplication and records residual inputs/outputs without promoting unmeasured flow | Direct lake balance and flow evidence tests |
| Qualification | Existing geometry/audit observations are complete | Returns first lake-specific diagnostic; `RegionalQualification` still owns overall regional status | Direct first-failure test and existing regional test |

Numerical kernels, tolerances, physical units, shoreline refinement, and unsupported-geometry outcomes remain unchanged.
