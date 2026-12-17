# Architecture qualification matrix - Phase 3B.4a.5.4.1

Scoped verdict for this subphase only. The parent Phase 3B.4a.5 verdict remains
`PARTIALLY_ACCEPTED`; the 5.3 distribution **12 PASS / 13 PARTIAL / 0 NOT_ENFORCED** is preserved
unchanged. No rule was promoted because research has fewer warnings.

Executed at the implementation commit in a clean task-owned worktree (no local harness
directories): `./gradlew architectureCheck --rerun-tasks --continue --no-daemon --console plain`
→ **exit 0**. The owner-tree invocation is also recorded: it fails ARCH-022 only because of the
owner's pre-existing local `worklogs/` harness directory (and one empty `private/` directory
created by a research run, removed). The clean-worktree receipt is authoritative for repository
content.

## Actual graph inventory (this revision)

| Scope | Classes | Packages | Package edges | Exact SCCs | Logical SCCs |
|---|---:|---:|---:|---:|---:|
| core | 708 | 8 | 13 | 0 | 0 |
| rendering | 38 | 10 | 3 | 0 | 0 |
| lwjgl3 | 49 | 11 | 8 | 0 | 0 |
| research (standalone) | 17 | 10 | 6 | 0 | 0 |
| android-debug | 1 | 11 | 1 | 0 | 0 |
| android-release | 1 | 11 | 1 | 0 | 0 |
| **combined** (android:debug representative) | **813** | 12 | 30 | 0 | 0 |

- Core main is exactly the 708-class baseline (unchanged).
- Combined grew from the pre-5.4 reference 804 to 813 because the research extraction added
  standalone research classes - it is not Core research leaking into the production graph.
- ARCH-015: 708 compiled kernel classes analyzed, no nondeterministic inputs; forbidden
  fixtures detected, seeded/injected/instrumentation controls accepted.
- Internal API: 708 production classes, 228 derived internal types enforced; ARCH-009 derived
  inventories 69 (geography), 103 (regionalstage), 40 (generation) internal types.
- ARCH-024: 396 research/test-only identities loaded for content inspection.
- Module resolution: production graphs OK for core/rendering/research/lwjgl3/android,
  isolated transitive-graphics fixture rejected, layout fixtures passed.
- Logical dependency fixtures (two-cycle, three-cycle, cycle-with-tails, multiple SCCs,
  same-package, production forbidden, etc.) all executed.

## Headless pin

`:core:headlessRuntimeQualification` PASS with fingerprint
`7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1` and all six negative
controls plus the permitted archive control (see `headless-runtime-verification.md`).

## Remaining limitations

ARCH-006/007/008/009/010/011/013/014/015/020/021/023/025 remain PARTIAL as documented in the
5.3 matrix (adapter/platform internals, data-flow proofs, dynamic inputs). ARCH-012's
standalone proof remains scoped to production variants/test scopes; minified/packaged Android
artifacts and dynamic code are still explicitly unqualified.
