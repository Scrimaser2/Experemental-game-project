# Terrain Capability Semantics

| Component | Source-supported meaning | Experimental L2 treatment |
|---|---|---|
| Original elevation | Regional raster; status and measurement scope retained | Indexed reads on PASS; source status remains explicit |
| Conditioned elevation | Regional conditioned raster | Indexed reads; never silently replaced by original values |
| Effective drainage | Regional downstream representation | Source qualification carried; no independent L2 hydrology qualification |
| Physical river crossing | Canonical ports, coordinates, route connector where present | Identity/metadata available; physical continuity remains unqualified |
| Lake footprint | Regionally scoped positive-coverage cells | Per-chunk positive-area intersection and clipped bounds; not gameplay-qualified |
| Lake shoreline/bathymetry | Historical geometric qualification incomplete | `UNSUPPORTED` where lake exists; `NOT_APPLICABLE` in lake-free regions |

Capability states are `AVAILABLE`, `PARTIALLY_QUALIFIED`, `UNSUPPORTED`, `UNSATISFIED`, `NOT_EVALUATED`, and `NOT_APPLICABLE`. A regional `PASS` does not qualify every component. `EXPERIMENTAL_BASELINE_ONLY` is not production gameplay readiness; any unsupported/unsatisfied lake/source condition makes the chunk unsuitable.
