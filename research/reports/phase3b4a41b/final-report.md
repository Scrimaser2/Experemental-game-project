# Phase 3B.4a.4.1b — Final report

## Verdict

`PHASE_3B4A41B_REGIONAL_ROUTING_PARTIALLY_ACCEPTED`

The central routing and repair implementation was moved out of `RegionalTerrainGenerator.generate` into routing-focused components and a bounded workspace. Baseline-versus-candidate fields match exactly for the measured five-case corpus. Full acceptance is withheld because RG06/RG07 and alternate request order were not run, several repair behaviors lack direct synthetic tests, and matched performance runs disagree on the size and direction of timing/allocation changes for some cases.

## Revisions

The previous phase implementation was already committed in the actual worktree. The reproducible current-phase baseline is `1cda2f3`; the routing implementation is `225387939ac40d6a95321e5d8b4088a786a26f89`. The supplied historical reference `b0183f0247eba6f4d79bfb5b78b6c65695070eae` remains distinct from this current-phase baseline.

## Implementation

`RegionalTerrainGenerator` now constructs `RegionalRoutingInput` and adopts the route-coupled state into `RegionalRoutingWorkspace`. Conflict-aware search, ordinary and typed adaptive transit, port relocation, route embedding, parent routes, terminal reconciliation, and the bounded local-source drainage repair loop live under `geography/regionalstage`. The generator preserves execution order and passes resolved state to existing validation/accounting/snapshot stages.

The original generator `generate` method fell from 1,483 Detekt LOC / cyclomatic 787 / cognitive 1,123 to 957 LOC / cyclomatic 303 / cognitive 296. This is a 35.5% LOC, 61.5% cyclomatic, and 73.6% cognitive reduction. The file is now 1,272 physical lines versus the recorded 2,425-line baseline. Lake and shoreline orchestration, final validation, and snapshot wiring still account for much of the remaining method.

## Differential characterization

Baseline `1cda2f3` and candidate `2253879` ran the same bounded benchmark over RG01–RG05, five measured samples, uncached and shared-contract modes. Seven field components across 5 cases × 2 modes × 5 samples produced 350 keys per revision; all keys matched and all 350 SHA-256 values were equal. Statuses were `PASS` for RG01–RG04 and `UNSATISFIED_CONSTRAINTS` for RG05 on both revisions. RG05 retained digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`.

The pinned `(24301, 0,0)` test retained digest `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd`. Within-run repeated generation and uncached/shared-contract equivalence are independently asserted by the benchmark. Alternate request order was not run.

## Verification

- Focused routing and generator selection: 16/16 passed.
- Full core: 202/202 passed.
- Rendering: 29/29 passed.
- Desktop (`lwjgl3`): 30/30 passed.
- Research module test task: no test suites configured; research regression tests in `:core:test` are included in the 202 passing tests.
- `:android:compileDebugKotlin`: passed (Android SDK XML version warning only).
- `architectureCheck`: passed; 70 regional-generation classes analyzed and all three negative fixtures detected.
- `:core:detektMain`: 126 findings. New orchestration classes have no findings; the moved existing path kernel and remaining generator method are listed in `static-analysis.md`.
- `:core:detekt`: 272 findings; repository `check` fails on this existing static-analysis debt.
- `git diff --check`: passed before implementation commit.

## Performance and limits

Five-sample runs were captured twice per revision. The first summary run showed improvements in several cases; the second diagnostic run showed 35–48% slower medians for RG05 and up to 14% slower RG02 timing, while other cases were neutral or faster. Min/max ranges overlap and stage metrics do not explain all of RG05's run-to-run difference. Allocation deltas also reverse between runs for RG05. Therefore no-regression is **not proven**; the possible restricted-case regression remains unresolved.

RG06 partial world-edge geometry and RG07 shared canonical features were not characterized. The adjacent provider request was measured but did not compare cross-region canonical identities. Direct synthetic tests for parent-route embedding, repair convergence/exhaustion, and all RT01–RT18 categories remain incomplete. See the acceptance matrix and remaining debt.

## Reproduction

Commands and bounded export settings are in [reproduction.md](reproduction.md). The source, test results, hashes, raw sample rows, performance analysis, Detekt reports, architecture gate, and fixture configuration are included alongside this report.
