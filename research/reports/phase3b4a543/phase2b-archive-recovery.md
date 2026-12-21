# Phase 2B archive recovery

Criterion: Q06. Classification vocabulary: AUTHENTIC_HISTORICAL /
REGENERATED_HISTORICAL / RECONSTRUCTED_FOR_CHARACTERIZATION.

## Search inventory (owner-authorized locations only)

| Target | Result |
|---|---|
| `core/build/terrain-research/noise-phase-2b/` in the owner tree | only `evaluation-seeds.csv` with 2 seeds (24301, 285101) and `noise-baseline-compatibility.csv`; no 200-seed tables |
| `~/Desktop/rpg*`, `~/Desktop/rpg_dev`, `~/Downloads`, task and historical worktrees under `~/.codex/worktrees` | no 200-seed Phase 2B archive (`hydrology-validation.csv`, `basin-metrics.csv`, `lake-metrics.csv`, `depression-metrics.csv`, `river-network-metrics.csv`) |
| Git history (`git log -S noise-phase-2b`, path history, `7e089c0` initial commit) | archive never committed; build output is ignored |
| 5.4.1 evidence (`compatibility-provenance-verification.md`, `reproduction.md`, raw logs) | explicitly records the archive as absent; only a 2-seed noise run was executed |
| `baseline-v6-status.md` / `terrain-baseline-v5` | v5 baseline directory not present on disk |

**Classification of any candidate archive: none found.** The 2-seed directory is not a
candidate (the runner requires exactly 200 parsed seeds).

## Source-grounded regeneration

Because no authentic archive exists, a deterministic campaign was executed with the
historical source-defined defaults (`TerrainNoiseOptionParser` at `1790b30`:
`count=200`, seeds `i*7919+17` with the final entry replaced by 24301, 24 calibration
seeds `900001+i*104729`, variants A–F, climate `controlled`, coefficient calibrated by
the runner itself):

```
./gradlew :core:terrainNoiseResearch \
  -PresearchArgs="--id=noise-phase-2b-regen --count=200 --pilot=false --png=false --out=<task-owned>" \
  --no-daemon --console plain
```

Exit 0. Output: 200 evaluation seeds (24301 present exactly once), 1200 rows per
per-seed table (200 seeds × 6 variants), manifest with calibrated coefficients.
Archive file SHA-256 values are recorded in `receipts/phase2b-regenerated-archive.sha256`
(e.g. `evaluation-seeds.csv` `901e8672…`).

**Classification: RECONSTRUCTED_FOR_CHARACTERIZATION.** It is source-defined and
deterministic, but it is not independently tied to the original Phase 2B archive
(no original manifest/hash exists to validate identity), so it cannot by itself
satisfy an acceptance criterion that requires authenticated historical comparison.
`REGENERATED_HISTORICAL` was considered and rejected for lack of validated historical
identity.

## Residual

Owner action if historical authentication is still required: provide the original
`noise-phase-2b` archive (or its manifest/hashes) from Phase 2B. Otherwise A08/A14
historical-authentication remains unproved; the compatibility run itself is qualified
in `phase2b-compatibility-qualification.md`.
