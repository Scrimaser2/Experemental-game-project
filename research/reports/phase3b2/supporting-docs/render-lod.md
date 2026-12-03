# Render LOD Policy

| Level | Nominal source spacing | Sample stride | Regular 250 m grid |
|---|---:|---:|---:|
| NEAR | 25 m | 1 | 121 vertices / 200 triangles |
| MEDIUM | 50 m | 2 | 36 vertices / 50 triangles |
| FAR | 125 m | 5 | 9 vertices / 8 triangles |

The final source index is retained in each axis, so terminal partial intervals can add a row or column and are not assumed square. Distance thresholds are 900 m and 2,500 m; the selected level uses a 10% hysteresis band. Only render mesh identity changes; geographic chunk identity, materialization settings, and content fingerprint are unchanged. Current implementation has no mixed-LOD transition triangles, so this LOD policy is functional but seam acceptance remains open.
