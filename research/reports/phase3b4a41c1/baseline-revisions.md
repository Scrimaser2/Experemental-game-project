# Baseline and source identities

## Authoritative history

| Role | Commit | Local result |
|---|---|---|
| Pre-lake-extraction baseline | `3f1115075dffcda0276b7c8e6302c9312f586ad5` | Present (`git cat-file -t`: commit) |
| Historical routing production implementation | `08661c4dc1f9e730826fab9a6a65d7560fe43e43` | Present (`git cat-file -t`: commit) |
| Lake orchestration production extraction | `0b7ed4ef6134ba6d914e0805b9e3e9ab6e0da102` | Present (`git cat-file -t`: commit) |
| Focused lake characterization | `e6ef744903503b4893f7ecde034be54ba22eddd6` | Present (`git cat-file -t`: commit) |
| Previous evidence content | `fc391e89bea928d8038f7bb11d3730df4eb86252` | Present (`git cat-file -t`: commit) |
| Previous manifest index / task baseline | `bfc4e4da66d8df18524337131fc218f0795224a3` | Present; exact current-task baseline |
| Final production source revision | `9464b0d0e5dfce92e79d636fe95874b735929bcc` | Two test seams; no other production changes |
| Final characterization revision | `262cdf357c1c34966160bcdad2c678a78be7b935` | LK contracts, request-order expansion and asserted RG05 aggregate digest |
| Final evidence checkpoint | Recorded in the external review archive manifest | Report/evidence commit follows all final checks |

The checked-out branch at task start was `main`, tracking `origin/main`, at `bfc4e4da66d8df18524337131fc218f0795224a3`. No staged or tracked local changes existed at task start. The only pre-existing local modification was the user-owned untracked file `research/reports/phase3b4a3/final-report — копия.md`; it is preserved and excluded from this phase.

The previous report's external GitHub lookup not resolving the extraction revision did not reflect the local repository: the extraction and all listed evidence revisions are present in local Git history.

## Historical generator fingerprints

| Source | SHA-256 |
|---|---|
| Baseline `RegionalTerrainGenerator.kt` at `3f1115075dffcda0276b7c8e6302c9312f586ad5` | `8ea53beac931fe8b0eaac616e7e0e562e9362669ead18eabd4d60291c66b2f78` |
| Extracted candidate `RegionalTerrainGenerator.kt` at the previous lake source revision | `3dc32a36281183562150f315807c3c2b35e256e31e1e05b22b47813d36b0fe4f` |

The extraction's generator hash remains unchanged in this task. `RegionalTerrainGenerator.kt` was not modified. The production diff is limited to the two narrow test seams in `RegionalLakePreparation.kt` and `RegionalLakeSpillwayFeedback.kt`; the exact file hashes are in `manifest.json`. The final production revision is `9464b0d0e5dfce92e79d636fe95874b735929bcc`; the final characterization revision is `262cdf357c1c34966160bcdad2c678a78be7b935`.
