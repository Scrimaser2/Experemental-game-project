# Architecture and numerical pins (fresh final gate)

Date: 2026-12-21. Raw logs in `raw/logs/`; JUnit XML in `raw/junit/`; pins receipt
`raw/junit/numerical-pins.json`.

## architectureCheck: exit 0

`./gradlew architectureCheck --rerun-tasks --continue --no-daemon`:

- combined: **813 classes, 12 exact packages, 30 package edges, 0 exact SCCs,
  0 logical SCCs**;
- per scope: core 708 classes / 8 packages / 13 edges; rendering 38 / 10 / 3;
  lwjgl3 49 / 11 / 8; research 17 / 10 / 6; android debug and release 1 each;
- ARCH-012 scanned 1,182 production classes across 7 scopes against 130
  test/verification-only classes from 5 test scopes;
- module resolution and logical dependency negative controls detected.

Attempts are kept separate: an initial background attempt was truncated, a second
attempt ran concurrently with it and failed with spurious unresolved references
and an ARCH-022 "unclassified root entry 'work'" caused by this session's working
directory inside the repo; the working directory was moved outside the repository
and the final serialized run exited 0. No source, rule or threshold was changed to
reach this result.

## Numerical pins (recomputed from fresh JUnit XML, `verify_pins.py`)

| Pin | Lines | SHA-256 | Match |
|---|---:|---|---|
| global | 18 | `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41` | yes |
| regional | 163 | `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af` | yes (126 RG_DIFF + 18 RG_IDENTITY + 18 RG_AGGREGATE + 1 RG07_CANONICAL) |
| RG01-PIN | asserted by passing `RegionalTerrainGeneratorTest` | - | yes |
| RG05 | `f2d79e49…` | - | yes (`UNSATISFIED_CONSTRAINTS` rows retained) |
| RG07 crossings | `raster:22495:22321#crossing:0`, `#crossing:1` | - | both canonical crossings |

Headless pin `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1`
and its six negative controls are carried from the 5.4.4/5.4.1 headless runtime
verification: the headless module is not part of this gate's command set and no
Kotlin/Java source changed in this phase. It is not claimed as freshly recomputed.

## Root check

`./gradlew check --continue` exit 1 solely at `:rendering:detekt` ("Analysis failed
with 7 issues"). No other task failed. Root is reconciled, not green: the seven
inherited Rendering findings belong to 5.5.
