# Phase 3B.4a.2 performance comparison

See `performance-comparison.md` for paired CPU workloads and limitations. The post-fix mesh-builder runs use 45 samples across three sessions and show 0.7–6.5% lower allocation medians than baseline at all LODs. NEAR/FAR timings are lower; MEDIUM and scheduler timings overlap within dispersion. The isolated GPU admission comparison uses 15 samples per revision with preallocated request keys: 3,082 ns/op (MAD 114) vs. 3,119 ns/op (MAD 116), both 288 B/op. Raw records and dispersion are included in `metrics/`.
