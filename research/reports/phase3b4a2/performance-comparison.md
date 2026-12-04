# Performance comparison

## Method

The focused runner was executed on baseline `d2d43a809760b3202f8097cddaf4ed2fca02d640` and the final working tree with the same Java 21.0.6 OpenJDK 64-Bit Server VM, same host, configuration and runner source. Each run used 10 warmups and 15 recorded samples per metric. Mesh workloads build a procedural 250 m chunk at 5 m spacing (51 × 51 vertices), with batches of ten. Nine CPU metrics were recorded, for 135 samples per run. Allocation figures are bytes per operation as estimated by `ThreadMXBean`; async worker allocation is not included where the metric runs on the coordinating thread.

The host reports arm64 while the JVM reports `Mac OS X x86_64`; this appears to be a translated JVM process. Core count and RAM could not be queried under the execution restrictions. These are CPU microbenchmarks, not GPU timings or full frame measurements.

## Results

Values are median nanoseconds/op with median absolute deviation (MAD), followed by median allocated bytes/op.

| Metric | Baseline | Final | Interpretation |
|---|---:|---:|---|
| Mesh NEAR | 2,745,058 (MAD 391,012); 3,344,859 B | 1,789,700 (MAD 324,095); 3,136,803 B | Lower time and allocation in this run |
| Mesh MEDIUM | 1,762,316 (MAD 77,004); 2,134,979 B | 1,749,683 (MAD 701,900); 1,864,390 B | Similar median time, high final dispersion |
| Mesh FAR | 1,354,862 (MAD 127,000); 1,802,091 B | 2,349,545 (MAD 1,137,317); 1,529,691 B | Higher final median, very high dispersion; needs another run |
| Surface query | 105,966 (MAD 3,918); 161,827 B | 111,328 (MAD 34,416); 120,835 B | Similar median, lower allocation; final variance high |
| Render coordination | 8,777 (MAD 285); 4,134 B | 5,227 (MAD 3,822); 4,134 B | Lower median, high final variance |
| Scheduler submit | 20,458 (MAD 4,417); 1,000 B | 37,834 (MAD 14,375); 1,000 B | Higher final median; investigate in a less noisy environment |
| Scheduler completion | 1,569,875 (MAD 62,542); 0 B | 1,456,625 (MAD 318,167); 0 B | Lower median, high final variance |
| Scheduler reported queue wait | 34,250 (MAD 10,333) | 130,042 (MAD 70,292) | Sensitive to worker scheduling; not a controlled latency comparison |
| Scheduler mesh build | 1,519,375 (MAD 67,000) | 1,213,542 (MAD 247,333) | Lower median, high final variance |

The distributions are noisy and mixed: the NEAR mesh workload improved, while FAR mesh and submission medians increased. With 15 samples and overlapping/high MADs, this is not enough evidence to claim a significant regression or a general speedup. The complete raw records are in `metrics/phase3b4a2-renderer-{baseline,final}.csv`. GPU admission accounting is not timed because the runner has no graphics context; it reports CPU allocation/accounting boundaries only. Graphical smoke evidence is partial; see `screenshots/README.md` and acceptance-matrix.md.
