# Experimental Resource Budgets

| Resource | Current limit |
|---|---:|
| Streaming workers | 1 |
| Streaming queued requests | 128 (existing config) |
| Streaming active/prefetch | 64 / 64 (existing config) |
| CPU mesh workers | 1 |
| CPU result queue | 32 |
| GPU upload queue | 32 |
| GPU uploads per frame | 2 |
| GPU upload time target | 2 ms/frame (soft; driver calls unbounded) |
| Resident terrain meshes | 128 |

Snapshot bytes remain an estimate, not JVM heap or RSS. GPU bytes are estimated from vertex/index payload arrays, not driver allocations. Overload currently defers mesh generation/upload or evicts inactive meshes; the streaming active-set budget failure remains explicit on the lifecycle entry. Queue high-water, deferred count, and upload budget overruns are visible to the HUD where implemented.
