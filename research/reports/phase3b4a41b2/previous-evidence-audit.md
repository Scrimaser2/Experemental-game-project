# Previous evidence audit

The prior package `phase3b4a41b1/performance/raw-samples.csv` has 1,100 data rows across ten process runs. It contains 500 `uncached`, 500 `shared-contracts`, and 100 `cached-provider` samples. The generation gate therefore uses exactly 1,000 samples and excludes all 100 cached-provider observations. Each run has ten observations for every supported case/mode and ten RG05 observations for each mode; all case/mode/run groups contain ten rows. There are 900 `PASS` and 200 `UNSATISFIED_CONSTRAINTS` generation records, consistent with the five-case corpus and RG05 restriction.

All 100 process/case/mode generation medians in `per-run-summary.csv` were recomputed from raw elapsed samples and matched within the CSV's 0.001 ms rounding. The prior block table was reconstructed directly from those medians; the outliers in RG03 and RG01 remain visible. The 1,000 generation rows use the two required uncached/shared-contract modes, and cached-provider measurements are retained only as a separate observation.

| RG03 mode | Block | A ms | B ms | C ms | C/A |
|---|---:|---:|---:|---:|---:|
| uncached | 1 | 204.987 | 177.617 | 186.376 | 0.909 |
| uncached | 2 | 183.085 | 207.172 | 176.384 | 0.963 |
| uncached | 3 | 181.187 | 175.230 | 337.815 | 1.864 |
| shared-contracts | 1 | 161.557 | 155.223 | 160.257 | 0.992 |
| shared-contracts | 2 | 157.225 | 171.806 | 155.141 | 0.987 |
| shared-contracts | 3 | 163.339 | 153.472 | 253.643 | 1.553 |

The supplemental C-only run has RG03 medians 188.354 ms uncached and 163.122 ms shared-contracts; allocation medians are 558,600,992 and 544,984,960 bytes. C block 3 RG03 allocation medians are 558,634,360 and 544,987,080 bytes. Reported GC time medians for uncached differ by 7.5 ms (11.5 versus 4.0 ms), much less than the 149.461 ms elapsed median difference; shared-contracts differ by 3.0 ms. This is correlation evidence only; it does not attribute the elapsed difference to GC.

Other observations preserved from the previous report: RG01 shared-contracts C/A was 1.220 in block 3; RG05 B/A changed sign across blocks; RG03 C/A was 1.553 shared and 1.864 uncached in block 3. The supplementary run does not control A/B. The prior experiment's cause remains unresolved.
