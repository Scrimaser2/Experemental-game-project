# Performance uncertainty

## What limits the conclusion

The fixed-C Stage 1 process-median ranges show that time variation was larger than the predeclared 5% review signal: wall max/min ranged from 1.61–2.51 across cases/modes, generation-thread CPU from 1.17–2.06, while allocation stayed within 0.2%. A/B/C matched ratios reduce some common variation but the primary C/A intervals still cross the 1.10 acceptance boundary in six gate rows: full RG04 wall and thread CPU in both modes, plus priority RG05 uncached wall and thread CPU.

Full-corpus RG04's high C/A interval is localized in block 05: wall ratios are 1.187 shared and 1.133 uncached, thread CPU ratios 1.220 and 1.196. The other two matched blocks are materially below 1.0; allocation is approximately unchanged. Priority RG05 uncached has a high block as well, while its C/A median is below one. These patterns do not establish a repeated C-specific performance cost.

Only three independent blocks exist for full-corpus comparisons. Bootstrap intervals over three values are coarse; repeated calls inside each process are not independent units. Failing to establish equivalence is not proof of regression. Conversely, favorable medians do not satisfy the predeclared no-regression gate where upper bounds exceed 1.10.

## Host and runtime evidence

The same-C repeatability stage showed material active CPU from Android emulator, VM/virtualization, browser renderer and Codex processes. JIT compilation continued during measurement even after the pipeline-3 warm-up. These conditions can affect observation, but no single cause explains the thread-CPU spread. The translated-runtime comparison is also descriptive and changes both architecture and JDK distribution/version.

The experiment did not exceed its fixed budget: 45 recorded attempts versus 47 allowed, 93.59 minutes of successful native process elapsed windows against 120 minutes, and both allowed JFR diagnostics consumed. A broad repeat is not justified by these data. Any follow-up should target process repeatability under controlled host load and the specific RG04/RG05 interval crossings, while preserving the original threshold and harness.
