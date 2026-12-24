# Line H - historical regional routing qualification

## Preserved historical statuses

| Source | Status |
|---|---|
| Phase 3B.4a.4.1b.2 | `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE` |
| Phase 3B.4a.4.1b.3 / 5.6 handoff | `PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY` |
| Lake performance | `NOT_PROVEN` |
| Owner decision | `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6` (a deferral is not a pass) |

Starting 6.1 does not change any of these. No A/B/C comparison was run and no
speed-up is claimed.

## Predeclared revisions

| Role | SHA | Local object | Worktree present |
|---|---|---|---|
| A - performance baseline | `1cda2f3f971046b155b29a137e386b7f55fd5db5` | yes | `/Users/redcollar/.codex/worktrees/phase3b4a41b3/...-A` |
| B - extracted routing | `225387939ac40d6a95321e5d8b4088a786a26f89` | yes | `...-B` |
| C - final production candidate | `08661c4dc1f9e730826fab9a6a65d7560fe43e43` | yes | `...-C` |

A -> B -> C is a linear chain; all three are ancestors of `origin/main` and of
the current HEAD `00271df`. The revisions are declared in
`benchmarks/scripts/benchmark_protocol.py` (`REVISIONS`) and in
`research/reports/phase3b4a41b2/baseline-revisions.md`. The current HEAD is
**not** assigned the C role.

## Previous attempts, limits and approvals

- Round 1 (10 warm-ups, 2000 ms stabilization, FULL export): three C JVMs,
  complete 60/60 exports, repeatability **FAIL**.
- Round 2 (approved single adjustment: 20 warm-ups, unchanged stabilization):
  three C JVMs, repeatability **FAIL** again.
- Consumed: six successful C-only JVMs, 12.116667 benchmark-process minutes of
  the 120-minute ceiling, zero invalid attempts, zero comparison processes.
- Approvals are per release/platform/harness and are transferred as markers.
  The existing markers belong to the historical Linux release; a new round
  would need a fresh host qualification and written approval.
- The documented first round is warm-ups=10, stabilization=2000 ms. A further
  round must not be initiated by the agent.

## Why no new H pilot was run in 6.1

The H protocol requires the immutable Linux release, the bundled Corretto
23.0.2 Linux JDK, six pinned guest CPUs, SFTP-transferred approval markers and
(at most) the already-approved C-only pilot. This session runs on the owner's
macOS arm64 host with no authorized VPS connection, no transferred markers for
a new release and no instruction to contact the VPS. Per the stage rules, H is
therefore limited to local analysis of the existing artifacts.

The C-only pilot was **not** re-run. No budget counter was reset and no new
release identity was created.

## Local analysis completed

- The 3B.4a.4.1b.3 evidence (rounds 1 and 2) was re-read: both rounds are
  complete and both failed the 5% repeatability gate; comparison was correctly
  blocked.
- The exact repeatability formula was recovered from
  `benchmark_protocol.py::repeatability_gate`:
  for every `(case, mode, metric)` the per-process median is computed over the
  measured samples, then `relative_spread = max(medians) / min(medians) - 1`,
  and the gate passes only if `relative_spread <= 0.05` for all 18 combinations.
  The denominator is the minimum process median; there is no averaging and no
  percentile substitution.
- The historical C evidence's field fingerprints are reused in this task as
  numerical pins for line L (1260 comparisons, 0 mismatches).
