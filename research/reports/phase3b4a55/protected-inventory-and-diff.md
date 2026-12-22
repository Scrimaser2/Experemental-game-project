# Protected inventory and diff

## Method

- `git ls-tree -r b7e2120` recorded blob identities for `core/src/main`, `core/src/research`, `core/src/test`, `core/src/headlessTest`, `research/src/main`, `research/src/test`, `tools/research`, `lwjgl3/src/main`, `android/src/main`, `assets`, `docs/architecture`, the root build files and all module `build.gradle` files (`protected-inventory-before.txt`, SHA-256 `8bbfd576c91f9510585a76da797512210890322a30da78cebd53f97044035b7b`).
- `git diff b7e2120 -- core research/src tools/research lwjgl3/src/main android/src/main assets docs/architecture build.gradle settings.gradle gradle.properties` is empty on the candidate.

## Result

No protected source, asset, Detekt configuration, architecture configuration, root build file or production platform source changed.

Two test-only Gradle additions are the only build-file deltas, both documented in the task scope:

| File | Delta | Effect |
|---|---|---|
| `rendering/build.gradle` | `testRuntimeOnly gdx-platform:natives-desktop` | native Pixmap support for render qualification tests; production configurations untouched |
| `lwjgl3/build.gradle` | new `glRuntimeQualification` JavaExec task | runs the test-only GL harness; no existing task modified |

## Assets

`assets/sprites/terrain_atlas.png` (`2a2e1046...`) and the font are byte-identical before and after; no tracked asset was written. The automatic `generateAssetList` task was watched during builds; `assets/assets.txt` remains unchanged (empty diff above).

## Owner workspace

The owner main worktree `/Users/redcollar/Desktop/rpg` was not modified: no reset, clean, rebase or checkout was performed there. Its pre-existing untracked `worklogs/` and one historical research report remain untouched.
