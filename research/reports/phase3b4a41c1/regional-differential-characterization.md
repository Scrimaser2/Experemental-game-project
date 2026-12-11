# Regional baseline/candidate differential

Schema: `regional-physical-state-v2`, produced by the existing `TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint`. The updated shared harness SHA-256 is `2d753a94ca1a26941d9a66617348fa4f42c759e72ce2686ef6f599db2a209f0e`.

| ID | Seed | Region(s) | Modes |
|---|---:|---|---|
| RG01-PIN | 24301 | `(0,0)` | uncached, shared-contracts |
| RG01 | 24301 | `(10,19)` | uncached, shared-contracts |
| RG02 | 285101 | `(11,16)` | uncached, shared-contracts |
| RG03 | 285101 | `(12,16)` | uncached, shared-contracts |
| RG04 | 24301 | `(9,14)` | uncached, shared-contracts |
| RG05 | 229668 | `(13,18)` | uncached, shared-contracts |
| RG06 | 24301 | `(21,0)` | uncached, shared-contracts |
| RG07 | 285101 | `(11,16)`, `(12,16)` | uncached, shared-contracts |

The same updated harness ran in an isolated worktree at pre-lake-extraction revision `3f1115075dffcda0276b7c8e6302c9312f586ad5` and on candidate source revision `262cdf357c1c34966160bcdad2c678a78be7b935`. There were 18 regional generator invocations per revision (nine regions × two modes). Each execution passed. Its seven physical-state component hashes matched across revisions in 126/126 comparisons. Structured records matched in 18/18 comparisons for status, graph identity, logical lake IDs, physical port IDs and lake graph edges. The aggregate `regional-physical-state-v2` digests also matched in 18/18 comparisons. Each region matched between uncached and shared-contract modes on both revisions.

RG05 remains `UNSATISFIED_CONSTRAINTS`; the updated runner asserts its established aggregate digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec` on both revisions and in both modes. No qualification is inferred. RG07 retains both canonical crossings `raster:22495:22321#crossing:0` and `raster:22495:22321#crossing:1`. The existing pinned RG01-PIN digest assertion remains in the full ordinary Core suite. The run reports RG06 digest `087bcf9baf2467b63d7f8d83fc901b36ddb2585b80e14eceb7a6f7eb23585b3b`, RG07 digest `d86ef80144cd3b208fca4f6fedfcb745c11811fa687d5bb15ae89ac7b48ad84b`; the established focused identities remain unchanged and are not rewritten to the new seven-component schema.

Raw baseline/candidate XML, per-component hashes, structured identity rows and run summary are under `characterization/`. Test duration is recorded as observation only; this one-run-per-mode comparison is not performance qualification.
