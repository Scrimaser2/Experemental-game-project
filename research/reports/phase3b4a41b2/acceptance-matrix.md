# Acceptance matrix

| Area | Requirement | Evidence | Result |
|---|---|---|---|
| Source | A/B/C and current revision identities verified | `baseline-revisions.md`; all 42 runtime identities audited | PASS |
| Remote history | Confirm whether C is remote or local-only; no push | GitHub commit found; no fetch/push | PASS |
| Native runtime | Pin and verify native JVM from each benchmark process | Corretto 23.0.2 ARM64; heap, G1, options, loaded class hashes retained | PASS |
| Translation diagnostic | Same C and harness on translated runtime | One Temurin 21.0.6 x86_64 C-only diagnostic; descriptive only | PASS, limited |
| Repeatability | Stable native C under predeclared time signal | Allocation stable; wall/thread CPU max/min far above 1.05 | FAIL |
| Matched design | Six priority and three full A/B/C blocks | 18 priority + 9 full successful runs; fixed permutations | PASS |
| Median gate | Every primary median ratio ≤1.05 | 9 rows exceed 1.05 | FAIL |
| Final C/A uncertainty | Every primary C/A 95% upper interval <1.10 | 6 rows ≥1.10 | FAIL |
| Confirmed regression | Establish repeatable revision-dependent mechanism | None isolated; C/A medians ≤1.05, intervals wide | NOT ESTABLISHED |
| Field determinism | A/B/C exact field equality | 4620 comparison rows; 0 mismatches | PASS |
| Functional tests | Core, research, rendering, desktop | 364/364 passed | PASS |
| Android | Compile Android target | `:android:compileDebugKotlin` | PASS |
| Architecture | `architectureCheck` and scope rules | 674 class files; dependency/root/scope and four fixtures verified | PASS |
| Static analysis | No new findings | `check` fails on inherited Detekt; normalized new identities: 0 | PASS, debt remains |
| Production correction | Change only if supported by evidence | No production source changes or supported mechanism | NO CHANGE JUSTIFIED |
| Budget | ≤47 recorded attempts, ≤120 min, ≤2 JFR | 45 attempts; 93.59 min native successful process windows; 2 JFR | PASS |
| Final qualification | Satisfy all strict performance gates | Repeatability and performance bounds unresolved | INCONCLUSIVE |

**Final verdict:** `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`

The preceding phase's verdict remains `PHASE_3B4A41B1_REGIONAL_ROUTING_ACCEPTANCE_PARTIALLY_CLOSED`. This qualification neither replaces it with a pass nor confirms a production regression.
