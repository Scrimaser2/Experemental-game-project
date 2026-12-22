# Baseline revisions

Date: 2026-12-22.

## Lineage

| Role | SHA |
|---|---|
| Phase 5.5 starting revision (= remote main when checked) | `b7e21204e3d6901b349fd11a35402ae1c603f631` |
| Tree of the starting revision | `52ca841231448dcd258bc54d5c9373a3e527ead9` |
| 5.4.4 base before closeout | `ab7f2878fd8e444af5d5cd47a959b20c7770a330` |
| 5.4.4 closeout implementation | `378832d6f146ced617849a41b65431a66311bed6` |
| Replay science candidate | `c1dba860f053918bcc9868ce5473b16d41ec2417` |
| Pre-5.4 scientific reference | `1790b300858d51d7b436705a968cd926c2b4e78c` |
| Legacy historical reference | `51c863afd9d615b351a029a9a544373602c4ffbe` |

`git fetch origin` followed by `git ls-remote origin refs/heads/main` returned `b7e21204e3d6901b349fd11a35402ae1c603f631`; the owner main and the new phase branch both descend from it, so no rebase or reset was needed and the two closeout commits were already present.

## Working trees

| Role | Path | Branch | HEAD |
|---|---|---|---|
| Owner main (untouched) | `/Users/redcollar/Desktop/rpg` | `main` | `b7e2120` |
| Implementation | `~/Desktop/rpg_dev/phase3b4a55-work/impl` | `phase3b4a55-rendering` | `b7e2120` + phase commits |
| Reference | `~/Desktop/rpg_dev/phase3b4a55-work/ref-b7e2120` | detached | `b7e2120` |

Before work, the owner tree had only pre-existing untracked entries (`worklogs/` and one historical research report with a non-breaking-space filename); they were preserved untouched.

## Toolchain and environment

- Host: macOS 26.3.1, Apple M1 Pro, 16 GiB RAM, 2560x1440 main display.
- JVM launcher: OpenJDK 24 (x86_64 under Rosetta); Gradle daemon JVM criteria: Java 21 (provisioned Adoptium 21.0.6 x86_64 at `~/.gradle/jdks`).
- Gradle wrapper 9.5.1, Kotlin 2.3.21, Detekt 2.0.0-alpha.3, LibGDX 1.14.2, LWJGL 3.4.1 constraint.
- Android SDK from the owner `local.properties` (`sdk.dir=...`), passed to worktrees through `ANDROID_HOME`; the owner file was not modified.

## Protected inputs (unchanged)

| Input | SHA-256 |
|---|---|
| `docs/architecture/detekt.yml` | `2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79` |
| `assets/sprites/terrain_atlas.png` | `2a2e1046f7b0d26ce8a358a0db713ccc754dc6961ea2fd28a1fd3dfd5447da95` |
| `assets/fonts/PressStart2P-Regular.ttf` | `034c77f1f05ec89421e4a63f0e3a4ca1ecf852cc6d2bf611f126f275728e017d` |

Git blob identities of the starting renderer sources matched the task brief exactly: `MenuScreen.kt` `8d20245f8bbcd0ab4def332b47148ec083390fc6`, `TileResolver.kt` `df3df544e9a0735316b16ab7dcdc43c7e5bbb726`, `GameAssets.kt` `6085666a34796258304c6736b23bad9e3e0a0330`, `Main.kt` `4f59600f1d0d9fbb4478b42846326027f9163de2`, `WorldMapGenerator.kt` `684d80575d4433b0493ed31cb3a8e1383853f2c8`, `WorldMapScreen.kt` `c219adc6b041dbd86cf2186e935ecd1daae94fac`, `WorldDiagnosticsTest.kt` `0cc864fae3c9dddfc3ece6411e2a7046dafe8919`, `Lwjgl3Launcher.kt` `2284dd8e6a0cdd9c84685f59ba9102d19d6baa7a`, `rendering/build.gradle` `3ff3b2b52be3c934da457f6bb1352acd2744b4f1`, `lwjgl3/build.gradle` `e10a080685c35f741a363ef4a9726e893679f3f2`.

## Baseline Detekt reproduction

Fresh `:rendering:detekt --rerun-tasks --continue --no-daemon --console plain` on the untouched reference produced exactly the seven documented findings. The raw XML SHA-256 is `a3e41f45bf51d72104b2e73edbb30361ba396f0227a01b6344d2dd249d84c983`, identical to the task brief's prior hash. The aggregate task exit is 1 solely because of those seven findings; every other scope is zero.
