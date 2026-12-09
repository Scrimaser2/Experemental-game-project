# Compact JFR profile summary

Profiles ran with the same fixed regional workload on A/B/C. They include JFR and in-call stage-metric overhead, so use them to compare broad CPU/allocation/GC sites, not as the primary timing gate. Full machine-readable top-method, allocation-by-class and GC-pause CLI outputs are retained as `jfr-{A,B,C}-*.txt`; raw ~30 MB recordings are excluded.

| Revision | Execution samples | Allocation samples | GC events | Young GC | GC pause total | Median pause |
|---|---:|---:|---:|---:|---:|---:|
| A | 6,843 | 15,474 | 458 | 439 | 591 ms | 0.934 ms |
| B | 6,548 | 14,202 | 420 | 418 | 467 ms | 0.846 ms |
| C | 5,870 | 13,594 | 448 | 441 | 464 ms | 0.780 ms |

Leading CPU sites are stable across revisions: `PriorityQueue.siftDownComparable` (A/B/C 15.65/12.03/14.65%), `RegionalTerrainGenerator.generate` (10.19/9.67/11.24%), VarHandle integer-array indexing (8.74/9.71/9.90%), integer comparisons (6.85/7.96/9.80%), and drainage ordering/other generation work. Leading sampled allocation classes also overlap: boxed `Integer` (22.54/23.17/24.13%), hash-map node arrays (12.58/12.02/14.85%), object arrays (12.28/12.59/13.97%), and byte arrays (12.68/10.72%; C lower in top rows). Allocation pressure is sampled allocation composition; it is not retained heap.

No routing result handoff appears as a unique top CPU or allocation site. The profile does not establish a timing outlier cause; the process ran x86_64 on an ARM64 host under translation.
