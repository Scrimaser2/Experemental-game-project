# Phase 3B.4a.4.1b.2 — Final report

## Verdict

`PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`

The strict no-regression contract was not satisfied. This is not a confirmed regression: no reproducible revision-dependent mechanism was isolated. Performance equivalence also was not established because same-C native time repeatability was poor and several C/A uncertainty bounds remain wide. The previous verdict remains `PHASE_3B4A41B1_REGIONAL_ROUTING_ACCEPTANCE_PARTIALLY_CLOSED`.

## What was qualified

Candidate C (`08661c4dc1f9e730826fab9a6a65d7560fe43e43`) was benchmarked in isolated A/B/C worktrees against A (`1cda2f3f971046b155b29a137e386b7f55fd5db5`) and B (`225387939ac40d6a95321e5d8b4088a786a26f89`). The primary runtime was native Corretto 23.0.2 ARM64 on an M1 Pro. A same-C translated Temurin 21.0.6 x86_64 diagnostic was retained separately. The actual benchmark worker verified its JVM options, architecture, class origin and compiled class hashes.

Three native C repeatability processes showed stable allocation (within 0.2%) but time medians varied by up to 2.51× wall and 2.06× generation-thread CPU. The six predeclared priority blocks and three full-corpus blocks completed with ten warmups and ten measured calls per case/mode. The maximum experiment budget was respected: 45 recorded attempts of 47, 93.59 minutes of successful native process elapsed windows of 120, and two of two JFR diagnostics.

Across the primary metrics, nine matched median ratios exceeded 1.05, and six C/A 95% upper intervals reached or exceeded 1.10. All C/A medians remained at or below 1.05; allocation C/A upper intervals remained below 1.10. Block directions vary, especially for full RG04 wall and thread CPU. These results call for an inconclusive outcome under the unchanged policy.

## Integrity and verification

- 4,620 matched A/B/C field-hash comparison rows: zero mismatches. The translated C run also matched its 420 field-hash entries against each comparable native C process.
- 364 functional tests passed; Android Kotlin compilation passed.
- `architectureCheck` passed with module direction, root layout, production scopes and forbidden-dependency fixtures checked.
- `./gradlew check` failed only because inherited Detekt debt remained: core full 272, core main 126, lwjgl3 4, rendering 7, research 18. Finding identity comparison found zero new or removed findings.
- No production source change or speculative optimization was made.

## Limitation and next action

High wall-time samples often exceed generation-thread CPU by large amounts. GC and JIT observations do not account for all of that interval, while host snapshots show substantial concurrent Android emulator, VM/virtualization, browser and Codex activity. The user chose to continue under that load; no process was stopped. These observations do not prove a specific cause.

No broad refactoring phase is recommended. If qualification is needed later, focus a new bounded study on repeatability under a manually controlled host load and on RG04/RG05 bounds, retaining the current thresholds and common harness.

See `acceptance-matrix.md`, `performance-comparison.md`, `performance-uncertainty.md`, `anomaly-investigation.md`, and `reproduction.md` for detailed evidence and commands.
