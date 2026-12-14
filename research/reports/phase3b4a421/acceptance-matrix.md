# Phase acceptance matrix

## Verdict

`PHASE_3B4A421_GLOBAL_REGIONAL_HYDROLOGY_VERIFICATION_COMPLETE`

This verdict covers verification of the 31 previously unresolved GH/RP/RD/RO contracts. It is not a new decomposition acceptance, not a physical qualification of geography and not a performance pass. Production source is unchanged from `3a353d3c30d59e4b4f032f7037a88db8f93410b2`; only task-owned JUnit contract fixtures and evidence were added.

| Area | Outcome | Evidence / remaining limit |
|---|---|---|
| Conservative global hydrology characterization | PASS | GH03/05/06/08/10/15/18 now have direct fixtures; GH25 retained publication is directly fingerprinted |
| Effective graph ordering and spatial paths | PASS | Canonical ascending ready order, raw-bit sum equality under reversed input, first-wins duplicate identity, exact unsupported spatial statuses |
| Regional partition characterization | PASS | RP01/08/11/17/21/22 direct fixtures; RP24 retained partition/contract stability across a second world |
| Regional drainage characterization | PASS | RD01/02/03/05/07/10/21/22 direct invalid-input, boundary, tie-order, threshold and retained-publication fixtures |
| Regional orchestration characterization | PASS | RO01/02/07/11/12/13/14/16 direct mapping, conditioning, flow-evidence, source-budget, diagnostic and message-order fixtures |
| Global/regional differential | PASS | 18/18 exact global fingerprints; 163 regional observations in both modes; fingerprints identical to the Phase 3B.4a.4.2 checkpoint |
| Physical qualification | NOT_APPLICABLE as a broad claim | Supported/restricted outcomes unchanged; RG05 stays `UNSATISFIED_CONSTRAINTS` |
| Performance | NOT_PROVEN | No matched throughput/allocation campaign; historical deferral remains exact |
| Repository static analysis | INHERITED FAILURE | Core 92/238, LWJGL 4, Rendering 7, Research 18 findings; zero production suppression changes |

## Coverage delta

| Matrix | Rows | Before | Now |
|---|---:|---|---|
| GH01–GH25 | 25 | 7 PARTIAL, 1 NOT_PROVEN | 25 PASS |
| RP01–RP24 | 24 | 6 PARTIAL, 1 NOT_PROVEN | 24 PASS |
| RD01–RD22 | 22 | 8 PARTIAL | 22 PASS |
| RO01–RO20 | 20 | 8 PARTIAL | 20 PASS |
| **Total** | **91** | **60 PASS / 29 PARTIAL / 2 NOT_PROVEN** | **91 PASS / 0 PARTIAL / 0 NOT_PROVEN** |

`PASS` means the listed behavior is directly asserted by executable fixtures or preserved frozen differential evidence. It does not convert structural coverage into physical qualification, performance proof or repository-wide static-analysis acceptance.

## Verification outcomes

| Gate | Outcome |
|---|---|
| Complete functional suites | PASS — 427 tests, 66 XML, zero failed/error/skipped |
| Global differential | PASS — 18/18 exact component fingerprints, SHA-256 `3f66bda9…2bf41` |
| Regional differential | PASS — 163 observations, both modes; pinned RG05/RG07 identities unchanged |
| Benchmark infrastructure unit tests | PASS — 26 tests |
| `architectureCheck` | PASS, exit 0; scopes 74/36/2/21/68/394/121; 130 source files and 834 compiled classes |
| Renderer architecture check | PASS, exit 0; `ARCH-TERRAIN` positive/negative gates |
| Android Kotlin compilation | PASS, exit 0; SDK XML v4 warning only |
| Core Detekt main / full Core Detekt | FAIL — 92 / 238 inherited findings, unchanged |
| Repository `check` | FAIL — inherited Detekt in Core/LWJGL/Rendering/Research |

## Performance and historic qualifications

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology performance: NOT_PROVEN
```

The owner-approved deferral is not a pass and does not cover a newly demonstrated regression. No historical A/B/C campaign or VPS job was restarted.
