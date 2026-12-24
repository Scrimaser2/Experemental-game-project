# AUD-56-02 - task graph versus actual execution

## Observation (5.6)

`research/reports/phase3b4a56/root-task-coverage.csv` has 160 rows. Every row
records `executed_in_root_check = "yes (root exit 0)"`, and the
`outcome_note` says "executed only inside root check; exit 0". The root check
did exit 0, but an exit code is a property of the build, not of an individual
task: a task can be `UP-TO-DATE`, `FROM-CACHE`, `NO-SOURCE`, `SKIPPED` or never
scheduled while the build still exits 0. The dry-run log
(`raw/verification/battery-logs/02-check-dry-run.stdout.log`) lists all 160
tasks as `SKIPPED` - which is the dry-run semantics, not an execution result -
so it corroborates the graph but cannot corroborate execution.

## What 6.1 does instead

1. The graph is captured separately: `./gradlew check --dry-run` ->
   `runs/regression/02-check-dry-run.stdout.log` (160 tasks, identical to the
   5.6 graph).
2. The execution is captured from the detailed Gradle log:
   `./gradlew check --rerun-tasks --no-build-cache --continue --no-daemon
   --console plain --info`.
3. `scripts/gradle_task_ledger.py` parses each `> Task :path [OUTCOME]` line
   of that log and writes one row per task with:
   `task_path, in_dry_run_graph, execution_outcome, skip_reason, origin,
   output_path`. Outcomes are distinguished as `EXECUTED`, `UP-TO-DATE`,
   `FROM-CACHE`, `NO-SOURCE`, `SKIPPED`, `FAILED` or `NOT_OBSERVED`.
4. No individual outcome is inferred from the build exit code, and Gradle's
   tracing is not part of any measured JVM workload (it runs outside the L
   measurement series).

The resulting ledger is `raw/task-attribution/check-task-ledger.csv`
(summary in `regression.md`).

## Disposition

ADDRESSED for 6.1. The 5.6 CSV is historical evidence and is left unchanged;
its inference is documented here as such.

## Remaining risk

- Gradle's `--info` line format is an implementation detail of Gradle 9.5.1;
  a future Gradle upgrade could change it. The raw log is retained so the
  ledger can be rebuilt.
- Tasks that produce no outcome line are reported as `NOT_OBSERVED`, never as
  success.
