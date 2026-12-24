# Phase 3B.4a.6.1 - performance measurement audit and local baseline

This directory is the compact delivery of the 6.1 work on branch
`phase3b4a61-performance-baseline`, revision
`00271df00ace3074c6c4ee8021ebed44d3897aeb` (start point; no production
change).

## Verdicts

- `PHASE_3B4A61_PERFORMANCE_BASELINE_PARTIALLY_ACCEPTED`
- `LOCAL_BASELINE = BLOCKED_REPEATABILITY` (3/3 valid forks, 6/6 pairs,
  6/18 gate combinations pass)
- `HISTORICAL_ROUTING = PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY`
  preserved; no new H pilot
- `NEXT_STEP = 6.2 first diagnoses the timing spread; profiling order
  afterwards is known-unsatisfied > lake-bearing > adaptive-routing`

## Documents

| File | Content |
|---|---|
| `measurement-plan.json` | frozen plan, SHA-256 `74406a0c…` |
| `inventory.csv` | every measurement tool with boundary, metrics and limits |
| `environment.md` | host, JVM, contention and unavailable telemetry |
| `provenance-and-isolation.md` | start point, worktrees, isolation |
| `historical-routing.md` | line H: A/B/C, preserved statuses, why no pilot |
| `gl-reference-provenance.md` | AUD-56-01: six separated identities + errata |
| `audit-56-03-parent-criterion-6.md` | AUD-56-03: Detekt coverage and MET recommendation |
| `audit-56-04-gl-handoff.md` | AUD-56-04: full-mode check, PNG availability, re-check |
| `smoke-test.md` | smoke run and experiment budget |
| `repeatability-analysis.md` | per-pair gate table and interpretation |
| `per-scenario-decisions.md` | RG03/RG04/RG05 decisions |
| `deviations.md` | L versus the historical protocol |
| `baseline-summary.csv` | within-fork and between-fork descriptive statistics |
| `regression.md` | Gradle/Python regression results |
| `acceptance-matrix.json` / `.md` | B01-B20, N01-N12 and NOT_RUN registry |
| `audit-ledger.csv` | the five 5.6 audit findings: disposition and risk |
| `reproduction.md` | exact commands, logs and exit codes |
| `manifest.json` / `manifest.sha256` | every file, size and digest |
| `raw-index.json` | index of the raw delivery |
| `handoff-to-phase3b4a62.md` | next-step decision |
| `final-report.md` | full report |

`raw/` contains the primary evidence kept inside the repository
(independent analysis, validation, controls ledger, process facts).

The external work directory
`/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/` keeps the source snapshot
and every run log; the larger raw delivery archive indexes it. The standalone
delivery is `/Users/redcollar/Desktop/rpg_dev/phase3b4a61-standalone/`.
