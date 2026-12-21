# Baseline revisions and immutable references

Phase: 3B.4a.5.4.3. All work was done in task-owned Git worktrees; the owner worktree
(`<owner-home>/Desktop/rpg`, branch `main`) was never reset, cleaned or modified.

| Role | Revision | How obtained |
|---|---|---|
| Owner starting HEAD (5.4.2 evidence) | `7c327f907754101dd007781efc8e12ecadc347ee` | `git rev-parse HEAD`; clean tracked tree |
| 5.4.2 implementation | `ecc5450edcc535036b8da28114f05ba15a59538d` | Git history present locally |
| 5.4.1 evidence / 5.4.2 start | `c948725a517ba3476d31c5811de8da7b3aa8bfa8` | Detached worktree `ref-c948725` |
| Independent pre-5.4 research reference | `1790b300858d51d7b436705a968cd926c2b4e78c` | Detached worktree `ref-1790b30` |
| Historical Legacy reference | `51c863afd9d615b351a029a9a544373602c4ffbe` | Detached worktree `ref-51c863a` |
| 5.4.3 implementation | `33f4f222c2a114f59795f0e6a364f3a48ce3b4bc` then `c1dba860f053918bcc9868ce5473b16d41ec2417` | Branch `phase3b4a543-impl` |

Untracked owner state preserved: `worklogs/` and
`research/reports/phase3b4a3/final-report — копия.md` were left untouched.

Toolchain: macOS Darwin x86_64 (Apple M1 Pro, 8 CPU), 16 GiB RAM, OpenJDK 24 launcher,
Gradle 9.5.1 wrapper, Kotlin 2.3.20, Python 3.14.7, 94 GiB free disk at start.
The Gradle daemon JVM is toolchain-managed (Java 21) per `gradle/gradle-daemon-jvm.properties`.

## Changes made in this phase

| Commit | Content |
|---|---|
| `33f4f222` | Replay source identity v2, fail-closed comparator admission, policy update, Kotlin/Python regression tests |
| `c1dba860` | LAKE_SOURCE_PARENT 22-vs-23 field producer fix plus declared legacy row alignment in the comparator |

No production hydrology, rendering, architecture rule, threshold or suppression was changed;
`docs/architecture/detekt.yml` SHA-256 remains
`2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`.
