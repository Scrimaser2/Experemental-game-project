# Revisions and environment

## Provenance

| Role | Revision / value |
|---|---|
| 5.4.4 evidence | `b7e21204e3d6901b349fd11a35402ae1c603f631` |
| 5.5 implementation | `385184449094e94d664acf456fab325a40613d25` |
| 5.5 evidence and observed GitHub main | `a6c99d69a6514282d20eb84121b55a55864dba1c` |
| Start of this phase | `a6c99d69a6514282d20eb84121b55a55864dba1c` (equal to `origin/main` at start) |
| Branch | `phase3b4a56-integrated` |
| Implementation commit | `656605eee1a26a0291c446c86502ca2a6b1488c3` |
| Evidence | a later commit on the same branch (a commit cannot contain its own SHA) |
| Push | not performed |

`git ls-remote origin main` returned `a6c99d69a6514282d20eb84121b55a55864dba1c`: main had not moved, so no
delta from a newer evidence revision had to be reconciled. The owner worktree
`/Users/redcollar/Desktop/rpg` was not modified (its pre-existing untracked `worklogs/` and the
preserved 3B.4a.3 report file were left untouched).

## Isolation

- Implementation worktree: `~/Desktop/rpg_dev/phase3b4a56-work/impl` (branch `phase3b4a56-integrated`).
- Clean verification worktree: `~/Desktop/rpg_dev/phase3b4a56-candidate` (detached at the implementation SHA).
- External working directories: `~/Desktop/rpg_dev/phase3b4a56-work/{baseline,candidate,fixtures,raw,delivery}`.
- No merge of owner branches; no push, PR, merge to main, reset --hard, clean -fd or branch overwrite.

## Environment

| Item | Value |
|---|---|
| OS / hardware | macOS 26.3.1, `arm64` (Apple M1 Pro) |
| Shell JVM (launcher) | OpenJDK 24 (x86_64 under Rosetta) |
| Gradle daemon JVM | Java 21 toolchain declared by `gradle/gradle-daemon-jvm.properties` |
| Gradle | 9.5.1 (wrapper) |
| Kotlin | 2.3.20 (Gradle-reported) |
| Python | 3.14.7 |
| LibGDX / LWJGL | 1.14.2 / 3.4.1 |
| GL context | Apple M1 Pro, `2.1 Metal - 90.5` (real LWJGL3/GLFW context; see the GL runtime section of `final-report.md`) |
| `local.properties` | present in both worktrees (ignored, contains only `sdk.dir`; its value is not published) |

The render qualification plan records `arch: x86_64` because the JVM runs under Rosetta even though
the hardware is arm64. Both facts are stated rather than collapsed.
