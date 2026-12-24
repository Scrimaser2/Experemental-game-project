# Handoff to Phase 3B.4a.6.2

## Where 6.1 leaves the performance work

- `LOCAL_BASELINE = BLOCKED_REPEATABILITY` on the owner macOS host: three valid
  forks, six pairs, but 12/18 gate combinations fail (all wall and thread-CPU
  metrics; all six allocation metrics pass).
- The host was heavily loaded (load average 15-34 on 8 logical cores, swap
  nearly full). Timing spread is established; its exact cause per metric is a
  hypothesis, not proven.
- `HISTORICAL_ROUTING` statuses are preserved: routing
  `BLOCKED_REPEATABILITY`, lake `NOT_PROVEN`, owner-approved deferral. No
  A/B/C comparison exists.
- Numerical correctness is qualified: every aggregate fingerprint matches the
  historical C evidence for RG03, RG04 and RG05, and RG05 keeps
  `UNSATISFIED_CONSTRAINTS`.

## What 6.2 should do first

1. **Diagnose the spread, not optimize.** Repeat the identical L pilot during
   an idle window (no owner VM/editor load) with the same plan, warm-ups,
   samples, stabilization and JVM flags. If wall/CPU still fail at 5%, add JFR
   (allocation + execution samples + GC) as a separate diagnostic run and
   attribute the variance before any profiling claim.
2. Only when repeatability passes, profile in this measured-cost order:
   `known-unsatisfied` (highest wall and CPU, ~321/227 ms uncached),
   `lake-bearing-scoped-balance` (~266/141 ms), `adaptive-routing`
   (~162/115 ms). Allocation is similar for all three (~583-607 MB uncached),
   so wall/CPU separates them.
3. Keep the 5% formula, thresholds, warm-ups/samples and FULL export exactly
   as they are. Do not pool macOS results with the Linux VPS campaign.

## Allowed claims from a partially qualified corpus

Correctness/determinism claims for RG03, RG04 and RG05 (both modes) are
allowed. Timing, throughput or regression claims are not - for any pair - until
the repeatability gate passes.

## Historical line H

Still blocked: a new C-only pilot requires a compatible Linux host, the
immutable release, transferred approvals and a fresh host qualification. The
120-minute counter must not be reset through a new directory or release.
