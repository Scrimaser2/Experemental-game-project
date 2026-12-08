# Performance comparison

The same runner, JVM, seeds, configuration, warm-up (one per mode), and five measured samples ran on `1cda2f3` and `2253879`. Region generation was uncached/shared-contract and bypassed provider result caching. Thread allocations were sampled with the JVM per-thread allocation counter. Initialization is reported separately by the runner.

Two matched five-sample pairs were captured: one SUMMARY run and one DIAGNOSTIC run. Diagnostic mode selected the five regional scenarios under a 1 MiB compressed-output budget; it retained 55 rows per revision with zero truncation. Individual samples are in `characterization/raw-samples.csv`.

| Case / mode | Summary run median ms Δ | Summary allocation Δ | Diagnostic median ms Δ | Diagnostic min–max ms, baseline → candidate | Diagnostic allocation Δ |
|---|---:|---:|---:|---|---:|
| RG01 uncached | +2.4% | −0.0% | +0.1% | 243.910–457.078 → 249.989–345.440 | −4.2% |
| RG01 shared | −13.7% | −0.0% | −2.3% | 205.350–254.444 → 178.405–234.161 | −4.5% |
| RG02 uncached | −23.5% | −12.9% | +14.4% | 186.886–346.651 → 183.766–331.350 | +5.3% |
| RG02 shared | −25.1% | −19.2% | +7.4% | 168.590–327.474 → 159.332–319.229 | +0.0% |
| RG03 uncached | +3.0% | −0.0% | −6.7% | 186.232–212.947 → 182.530–203.928 | −0.0% |
| RG03 shared | −2.4% | −0.0% | −3.4% | 166.848–234.558 → 156.433–198.011 | +0.0% |
| RG04 uncached | −13.8% | −0.2% | +0.2% | 278.649–356.126 → 274.867–380.299 | −0.1% |
| RG04 shared | +0.0% | −0.2% | +0.5% | 227.149–249.761 → 220.414–279.713 | −0.1% |
| RG05 uncached | +5.4% | −7.0% | +34.7% | 672.758–778.506 → 903.348–920.585 | +11.5% |
| RG05 shared | +21.3% | −7.9% | +47.5% | 509.438–527.106 → 735.096–823.812 | +6.4% |

The second pair shows a material RG05 timing increase and allocation growth; the first pair shows a smaller timing increase and lower allocations. RG02 also changes from a large improvement to a moderate slowdown between pairs. Stage medians do not explain the full RG05 total-time delta, and the runs were not interleaved. The evidence therefore cannot distinguish code regression from environment/measurement variation; the no-regression criterion remains **NOT_PROVEN**. Do not treat these measurements as a successful performance gate.

The exports are compact: summary artifacts are below 200 KB per revision, and each diagnostic gzip is under 4 KB. No full or raster export ran.
