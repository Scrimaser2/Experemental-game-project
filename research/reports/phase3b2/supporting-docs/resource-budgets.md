# Resource Budgets

| Budget | Default |
|---|---:|
| Active radius | 2 chunks |
| Prefetch radius | 3 chunks |
| Active chunks | 64 |
| Prefetch candidates | 64 |
| Workers / in-flight | 1 / 1 |
| Queued requests | 128 |
| L2 cached inactive snapshots | 128 |
| Estimated retained snapshots | 128 MiB |
| Completions per update | 4 |
| Completion processing budget | 2 ms |
| Sample spacing | 25 m |

Interest sources are capped at 16 and each radius at 8 chunks. Cache bytes are estimates, not measured heap or RSS. The estimator includes primitive elevations, coordinate arrays, metadata and feature allowance. Active and inactive snapshots both count toward the estimated retained budget; LRU eviction selects inactive entries only. Active admission is rejected explicitly when the count or estimated memory budget cannot fit another snapshot. L1 has its own existing bounded provider cache and statistics are exposed separately. Runtime counters report L2 estimates and queue/cache high water marks. The worker's single just-completed snapshot can transiently exist before coordinator publication.
