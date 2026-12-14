# Deterministic kernel boundaries (ARCH-015)

## Mechanism

`:core:deterministicKernelArchitectureCheck` disassembles every compiled class in the numerical
kernel scope with `javap -p -c` and inspects actual constant-pool method references. Class-level
dependency inspection alone cannot distinguish an allowed timing call from a nondeterministic
numerical input, so the rule is invocation-aware.

## Scope

| Item | Value |
|---|---|
| Packages | `com.dungeonMaster.generation`, `geography`, `terrain`, `spatial`, `runtime.terrain`, `runtime.streaming`, `terrainresearch` |
| Discovered compiled classes | 617 (automatic, no class allowlist; equals the complete core main compiled set) |
| Source set | core main (production) |

## Policy

| Reference | Status | Rationale |
|---|---|---|
| `Math.random` | prohibited | unseeded global randomness |
| `ThreadLocalRandom` | prohibited | thread-local unseeded randomness |
| `UUID.randomUUID` | prohibited | random identity |
| `java.util.Random()` no-arg constructor | prohibited | unseeded randomness |
| `System.currentTimeMillis` | prohibited | wall-clock time |
| `Instant.now`, `Clock.systemDefaultZone`, `Clock.systemUTC` | prohibited | wall-clock time |
| `System.nanoTime` | allowed | timing instrumentation in runtime scheduling and metrics |
| `java.util.Random(seed)` | allowed | explicitly seeded |
| Injected primitive/clock values | allowed | explicit deterministic input |

## Result

- Production kernel classes: **0 forbidden references**.
- Negative fixtures compiled and analyzed by the same scanner:
  `ForbiddenClockFixture` (`System.currentTimeMillis`), `ForbiddenRandomFixture`
  (`Math.random`, `UUID.randomUUID`, unseeded `Random()`, `ThreadLocalRandom`).
  Every prohibited source was detected.
- Accepted control `AllowedDeterministicFixture` (seeded `Random(42)`, injected `long`,
  `System.nanoTime` instrumentation) was **not** reported.

## Limitations

- Static references cannot prove numerical determinism; the existing repeated-run and
  differential characterization tests remain the behavioral evidence.
- Mutable global static state and implicit environment configuration are not exhaustively
  detected by this mechanism; they remain governed by code review and determinism tests.
- Research diagnostics and benchmark runners are a separate scope and may legitimately use
  wall-clock time (for example `Phase3A4bRuntimeBenchmark`).
