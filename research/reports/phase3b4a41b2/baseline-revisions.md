# Baseline revisions and worktree qualification

| Role | Full revision | Finding |
|---|---|---|
| Historical implementation | `b0183f0247eba6f4d79bfb5b78b6c65695070eae` | Prior-phase historical reference. |
| Performance baseline A | `1cda2f3f971046b155b29a137e386b7f55fd5db5` | Present in local object database and benchmarked in isolated worktrees. |
| Extracted routing B | `225387939ac40d6a95321e5d8b4088a786a26f89` | Present in local object database and benchmarked in isolated worktrees. |
| Final production candidate C | `08661c4dc1f9e730826fab9a6a65d7560fe43e43` | Present in the local object database, an ancestor of local `origin/main`, and confirmed by GitHub commit search. |
| Prior characterization source | `a6782c22d9a84caac0362c00bd4b283e80c2b007` | Retained in the preceding evidence package. |
| Prior evidence baseline | `0d05a524289c668225667f3ff78a42cb65933bc2` | Historical reports and measurements preserved. |
| Current checkout | `9cb9689ad9dde767dbb0b4826454b40c6761dd4f` | Branch `main`; equals locally stored `origin/main`. |

The C commit was found remotely at [08661c4](https://github.com/Scrimaser2/Experemental-game-project/commit/08661c4dc1f9e730826fab9a6a65d7560fe43e43). No fetch or push was performed. The local tracking ref is not represented as a fresh fetch.

There are no current uncommitted changes under production source directories (`core/src/main`, `research/src/main`, `rendering/src/main`, `lwjgl3/src/main`, or `android/src/main`). The two tracked worktree changes are limited to `core/build.gradle` benchmark task configuration and `core/src/research/.../Phase3A4bRuntimeBenchmark.kt`. The executed harness snapshot is retained at `benchmark/Phase3A4bRuntimeBenchmark.kt`, SHA-256 `f4e7943a8b1dcd0542fdbcea222705296be61fc9c5fceaf0d9d95dac7d36d213`. The current research source has only a post-measurement behavior-preserving extraction of telemetry counter helpers to avoid new Detekt findings; its SHA-256 is `0920178dd13d959e7bf3462989e931757df70c02ecdc47e369441d0620f5c4ea`. The measured binary data is tied to the exact snapshot hash above.

Benchmark revisions were checked out into separate detached worktrees under `/private/tmp`, with separate build outputs. One benchmark JVM ran at a time. Temporary Java selection and benchmark-task options were applied only inside those worktrees. The three incomplete attempts were retained and not included in comparison summaries.

An unrelated untracked copy under `research/reports/phase3a4a3/` was preserved and excluded from this phase.
