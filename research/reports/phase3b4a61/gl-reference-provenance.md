# AUD-56-01 - provenance of the GL reference report

## Observation

`reference-report.json` is byte-identical in the 5.5 delivery
(`research/reports/phase3b4a55/raw/gl/reference-report.json`) and in the 5.6
fresh comparison (`research/reports/phase3b4a56/raw/gl-fresh/reference-report.json`):
SHA-256 `cc161a7ed293df6f3a5ec55ad4d7ff4ec710c29913c5adfd8b255c4ce4bac63c`,
10966 bytes.

The historical reference worktree is `~/Desktop/rpg_dev/phase3b4a55-work/ref-b7e2120`
with HEAD `b7e21204e3d6901b349fd11a35402ae1c603f631` and uncommitted harness
changes. The 5.6 receipt records the reference revision as
`a6c99d69a6514282d20eb84121b55a55864dba1c` (the 5.5 evidence commit).

## Separated identities

| Field | Value | Basis |
|---|---|---|
| producerCommit | `b7e21204e3d6901b349fd11a35402ae1c603f631` | HEAD of the only reference worktree; **inferred**, not embedded in the artifact |
| producerTree | `111043c697a34601ea99e965876c6710eb658234` | dirty-state tree from `git stash create` = `c2b10b153c7116dc3132478c6d1b0468dd982d6b` (synthetic commit, not history) |
| dirtyPatchHash | `517ead6915a4eb9fec61eab9de4b7fb230197937b2df93efbf63daec6281abf7` | SHA-256 over `TRACKED\n` + `git diff` bytes + `UNTRACKED <path>\0<len>\0<sha256>\n` manifest |
| buildWiringPatchSha256 | `7f0be31f53d0c3bd5210d8d5c6b6158ff9208c5e4568d444c78d39a30bf9faeb` | `git diff -- lwjgl3/build.gradle rendering/build.gradle` |
| harnessSourcesDigest | `7069dd205e95b002c62e0fcb9887152027d9c1bb068b8f691ba05bb085740a10` | framed SHA-256 (`<path>\0<len>\0<sha>` sorted) over `GlRuntimeQualification.kt` (`ca117b68…`) and `RenderQualificationTest.kt` (`65e06d06…`) |
| evidenceCommit | `a6c99d69a6514282d20eb84121b55a55864dba1c` (5.5), `00271df00ace3074c6c4ee8021ebed44d3897aeb` (5.6) | commits that publish/cite the artifact |
| artifactDigest | `cc161a7ed293df6f3a5ec55ad4d7ff4ec710c29913c5adfd8b255c4ce4bac63c` | SHA-256 of the report |

The worktree's tracked modifications and untracked harness files at b7e2120
are listed in the external work log (`runs/gl-reference-provenance/`), and the
harness sources are byte-identical to the committed content at `a6c99d6`
(`git show a6c99d6:… | sha256sum` equals `ca117b68…` and `65e06d06…`). The build
wiring existed only as an uncommitted patch.

## What is provable

- The artifact is exactly the file delivered by 5.5 and reused by 5.6.
- The reference PNG set at `phase3b4a55-work/runs/ref-gl-a` (tree SHA-256
  `9defaf15f24a55e1b5f0b8bf52a3383d22028368493892b083fcc6bb817a570f`)
  matches the capture digests in the report, and the 5.6 external inventory
  records that directory as the source of the compared PNGs.
- The only reference worktree present is at b7e2120, and it contains exactly
  the harness sources and wiring needed to produce the run.

## What is not provable

`reference-report.json` (schema `gl-runtime-qualification/1`) contains no
revision, harness digest, command line or timestamp. It records `schema`,
`failed`, `window`, `gl`, `glErrors`, `captures` and `events` only. Therefore the
exact producer commit cannot be proven from the artifact itself; the linkage is
circumstantial (worktree state, harness digests, PNG inventory). `producerCommit`
is reported as inferred and the exact producer identity as **UNKNOWN** where
independent proof would be required.

## Errata (without replacing the old receipt)

The 5.6 receipt field `revisions.reference=a6c99d6` names the 5.5 *evidence*
commit, not the commit that produced the reference run. The producer worktree was
`b7e2120` plus an uncommitted harness patch. Because the harness content is
byte-identical to `a6c99d6`, the attribution is content-equivalent but not
provenance-correct. The historical receipt is left unchanged; this errata is the
recorded correction.

For new benchmark data, a receipt that binds a producer revision must be
rejected unless the producer identity is derivable from a retained worktree
manifest (commit + tree + dirty patch + harness digest), not from an evidence
commit alone.
