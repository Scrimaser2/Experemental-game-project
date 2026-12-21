# D-infinity independent raw-bit qualification

Criterion: Q08 / original A05 flow part. No performance claim is made.

## Method

- Observation-only harness `DInfinityRawBitObservationTest.kt`
  (SHA-256 `02835064328074dc7c5205ff6357f4f4769562ea0395e8673c3ead4a472960c1`)
  copied as a test-only overlay into isolated worktrees, executed, then removed
  (`git status` clean before and after each run).
- Same exact harness source executed at the independent pre-5.4 reference
  `1790b300858d51d7b436705a968cd926c2b4e78c` and at the final candidate
  `c1dba860f053918bcc9868ce5473b16d41ec2417`.
- Within each revision the optimized `DInfinityFlowRouter` and the independent
  object-per-facet `DInfinityReferenceRouter` are both observed on the same immutable
  inputs; the harness never feeds one implementation into the other.
- Encoding: explicit raw bits (`Float.floatToRawIntBits`, `Double.doubleToRawLongBits`)
  as fixed-width hex, null tags, emitted list order, LF records. Inputs are hashed before
  and after each case to detect mutation.

## Corpus (17 routing/accumulation cases + 2 invalid-contract controls)

- Analytic planes E/W/N/S, diagonal, exact 22.5° facet boundary; peak, saddle,
  ranked flat, flat sink; coastal random (land mask), random 16, random 32 with holes,
  random 350 (diagnostic); real generated NoiseFields at 175 for seeds 24301, 285101,
  229668 (SIMPLEX_PRODUCTION_CALIBRATED, CONTROLLED, 0.77466691f).
- Runoff arrays include `0.0`, `-0.0` and positive values; signed zero is preserved in
  the raw-bit stream.
- Invalid controls: mismatched height-array size and NaN runoff are rejected
  (`IllegalArgumentException`) with input unchanged; they are not compared as
  successful routing.

## Results

| Observation | Reference 1790b30 | Candidate c1dba86 |
|---|---|---|
| Observation file SHA-256 | `bcd68fc79cc83251dbe6f375af62f793d26a7f5175c6f2bca6ac53a252209eea` | same |
| Lines | 435,953 | 435,953 |
| `cmp` reference vs candidate | | **identical** |
| OPT vs REF raw fields per case | equal for all 17 cases | equal for all 17 cases |

Every case section (all OPT/REF flow records, ACCDIGEST, ACC/TOPO rows for size ≤ 32,
BALANCE) is byte-identical between the two revisions. No epsilon was used.

## Negative controls on the observation grammar

`scripts/dinf_controls.py` mutates exactly one semantic at a time and requires strict
detection with a first-difference report (`receipts/dinf-controls.json`):

| Control | First difference |
|---|---|
| single weight bit flipped | weightA `0000000000000000` → `0000000000000001` |
| receiver changed | recvA 9147 → 9148 |
| terminal changed | MAP_EXIT → CLOSED_SINK |
| signed zero | weightA `0000000000000000` → `8000000000000000` |
| null tag removed | recvB `-` → `0` |
| record order swapped | from 10 vs 11 |
| ACCDIGEST mutated | ...336732 → ...336730 |

All seven were detected. History note: the historical Replay hash grammar uses
`Double.toBits()` (canonicalizing NaN); this harness uses `doubleToRawLongBits` and does
not alter the Replay grammar.

## Commands

```
cp work/harness/DInfinityRawBitObservationTest.kt \
   core/src/researchTest/kotlin/com/dungeonMaster/terrainresearch/
./gradlew :core:researchTest --tests "*DInfinityRawBitObservationTest*" --no-daemon --console plain
# output written by the harness to core/dinf-rawbit-observations.txt, moved out, overlay removed
```
Logs: `work/logs/dinf-candidate.log`, `work/logs/dinf-1790.log` (both exit 0).
