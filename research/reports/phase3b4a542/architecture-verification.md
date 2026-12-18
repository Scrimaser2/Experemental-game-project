# Architecture verification

## Clean-worktree gate

Executed in a detached clean worktree of implementation commit
`ecc5450edcc535036b8da28114f05ba15a59538d` (ignored `local.properties` copied in only to
provide `sdk.dir`; no tracked file changed):

```
./gradlew architectureCheck --rerun-tasks --continue --no-daemon --console plain
ARCH_EXIT=0
```

Raw log: `raw/logs/architecture-clean.log`.

Measured graph contracts (unchanged from the 5.4.1 baseline):

| Scope | Classes | Exact packages | Package edges | Exact SCCs | Logical SCCs |
|---|---:|---:|---:|---:|---:|
| Core main | 708 | 8 | 13 | 0 | 0 |
| Rendering | 38 | 10 | 3 | 0 | 0 |
| lwjgl3 | 49 | 11 | 8 | 0 | 0 |
| Standalone research | 17 | 10 | 6 | 0 | 0 |
| Android debug / release | 1 / 1 | 11 / 11 | 1 / 1 | 0 | 0 |
| **Combined** | **813** | **12** | **30** | **0** | **0** |

Also executed and passed inside the gate:

- `logicalDependencyArchitectureCheck`: 708 compiled production classes, no package SCCs or
  forbidden directions; all analyzer fixtures OK (acyclic, 2-/3-cycles, diamond, tails,
  same-package, logical SCC variants, unclassified, coverage ghost, duplicate inventory,
  unresolved external/expected/internal, empty scope, production forbidden edges, unlisted).
- `ARCH-015`: 708 compiled kernel classes; deterministic-kernel fixtures OK.
- `internalApiArchitectureCheck`: 708 production classes, 228 derived internal types enforced;
  platform/signature fixtures detected.
- `productionTestIsolationArchitectureCheck` (ARCH-012): 1,172 production classes across
  7 scopes scanned against 127 test/verification-only classes from 5 test scopes.
- `headlessRuntimeQualification` (ARCH-024): pinned fingerprint
  `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1` reproduced in a separate
  graphics-free JVM; wrong-fingerprint, forbidden-graphics-classpath, neutral-named
  Android/research/test archive and unreadable-archive controls detected; permitted neutral
  archive accepted.
- ARCH-002/016/017/019/022 checks passed in the clean tree.

## Root check

```
./gradlew check --continue --no-daemon --console plain
ROOT_EXIT=1
```

Raw log: `raw/logs/root-check-clean.log`. The only failed task is
`:rendering:detekt` (7 inherited findings). All functional tests (457), Android
debug/release compilation, every Detekt scope except rendering, all architecture checks and
headless qualification passed. Root EXIT=1 is therefore the inherited rendering debt, not a
new failure and not a PASS.

## Owner-tree deviation (not used as repository evidence)

The owner's worktree contains the unrelated untracked root entry `worklogs/`, which triggers
ARCH-022 in the owner tree:

```
$ python3 tools/architecture/module_resolution_check.py --policy tools/architecture/module-policy.json --layout .
{"kind": "unclassified-root-entry", "message": "ARCH-022 unclassified repository root entry 'worklogs'", "rule": "ARCH-022", "target": "worklogs"}
root-layout: 1 violations
```

Raw log: `raw/logs/owner-tree-layout-check.log`. The owner's files were preserved; the clean
worktree result is the repository evidence.

## No production leakage

The implementation diff `c948725..ecc5450` touches only the research source set, one research
test and one verification-only comparator policy. Production class counts and graph edges above
are identical to the measured baseline, proving no production leakage from the decomposition.
