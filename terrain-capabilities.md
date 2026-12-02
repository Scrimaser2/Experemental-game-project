# Terrain Capability Semantics

| Component | Source-supported meaning | Experimental L2 treatment |
|---|---|---|
| Original elevation | Regional terrain raster | Available on a `PASS` region, partial otherwise |
| Conditioned elevation | Drainage-conditioned regional raster | Same status as source region |
| Effective drainage | Regional downstream representation | Qualification follows source region |
| Physical river crossing | Regional physical ports and crossing coordinates | Canonical IDs preserved; physical correctness follows source status |
| Lake footprint | Regional lake identifiers/fractional footprint data | Kept discoverable, not authorized as gameplay geometry |
| Lake shoreline/bathymetry | Historical geometric qualification incomplete | Explicitly unsupported when lakes are present |

Absence and unsupported are distinct: a lake-free region has no lake geometry to query; a lake-bearing region reports lake geometry as unsupported. No historical tolerance or qualification label changes in this phase.
