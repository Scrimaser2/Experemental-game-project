# Regional baseline/candidate differential

Schema: `regional-physical-state-v2`, produced by the existing `TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint`. The shared harness SHA-256 is `a3a1e70b778c6b63424399b7409f08010346e001dc0182204b30b7428bd40082`.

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

The same harness ran in an isolated worktree at the pre-lake-extraction revision `3f1115075dffcda0276b7c8e6302c9312f586ad5` and in the candidate checkout. There were 18 regional generator invocations per revision (nine regions × two modes). Each execution passed. Its seven physical-state component hashes matched across revisions in 126/126 comparisons. The additional structured records matched in 18/18 comparisons for status, graph identity, logical lake IDs, physical port IDs and lake graph edges. Each region also matched between uncached and shared-contract modes on both revisions.

RG05 remains `UNSATISFIED_CONSTRAINTS`; no qualification is inferred. RG07 retains both canonical crossings `raster:22495:22321#crossing:0` and `raster:22495:22321#crossing:1`. The existing pinned RG01-PIN digest assertion and RG05 aggregate digest assertion remain in the full ordinary Core suite. The established RG06/RG07 focused digest identities are retained in the previous-phase evidence and are not rewritten to the new seven-component schema.

Raw baseline/candidate XML, per-component hashes, structured identity rows and run summary are under `characterization/`. Test duration is recorded as observation only; this one-run-per-mode comparison is not performance qualification.
