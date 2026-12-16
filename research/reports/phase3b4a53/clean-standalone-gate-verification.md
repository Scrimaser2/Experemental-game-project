# Clean standalone gate verification - Phase 3B.4a.5.3

Purpose: prove ARCH-012 from a clean tree without stale build artifacts
(AUD-52-05/06 entry conditions), exercised standalone rather than only inside
the full `architectureCheck` graph.

Method:

```bash
git worktree add /private/tmp/rpg-arch012-clean HEAD   # d1dab3b, no build/ directories
cp local.properties /private/tmp/rpg-arch012-clean/    # machine-local sdk.dir only
cd /private/tmp/rpg-arch012-clean
./gradlew :core:productionTestIsolationArchitectureCheck --no-daemon --console plain
```

The first attempt failed closed on the missing Android SDK location (expected:
`local.properties` is machine-local and not committed); after provisioning that single
environment file the standalone invocation passed with EXIT 0 from completely fresh
build directories. Retained log: `raw/final/clean-standalone-arch012.log`.

Result (identical to the in-tree final run):

- 945 production classes across 7 scopes (core:main 708, core:research 140,
  rendering:main 38, lwjgl3:main 49, research:main 8, android:debug 1, android:release 1)
  scanned against 123 test/verification-only identities from 5 test scopes.
- All compiled fixtures detected (field reference, class-literal reference, missing
  symbol, neutral archive) and legitimate consumers accepted.
- No stale artifact contributed: the worktree had no `build/` output before the run;
  every inventoried class was produced by the task graph dependencies declared in
  `core/build.gradle` (including rendering/lwjgl3/research `testClasses` and Android
  debug+release compilation).

The worktree was removed after evidence capture; no repository files were altered by it.
