# Phase 3B.4a.2 performance comparison

Status: `NOT_RUN`.

No paired five-sample measurements were collected for the baseline revision `d2d43a809760b3202f8097cddaf4ed2fca02d640` and implementation `2773efc5995d731f9e1e8a0aad0422e35cb2db5e`. Therefore this report makes no performance-preservation claim and includes no invented median, dispersion, allocation, or high-water numbers.

The fake GPU test verifies accounting invariants at allocation time, including peak reservations, but it is a correctness assertion rather than a performance measurement. Estimated vertex/index bytes are not measured driver memory.

Required follow-up workload: same JVM, hardware, JVM flags, fixture snapshots, LODs, spatial config and queue budgets on both revisions; at least five repetitions where inexpensive. Record CPU build, submit/completion wait, render coordination, admission accounting, surface query, allocation volume, queue/resident/reserved high-water marks and median/dispersion. Avoid global hydrology benchmarks.
