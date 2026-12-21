# Replay clean-revision characterization (Q04)

All runs use task-owned worktrees, separate build roots and separate output
directories. No `cherry-pick -n`, no shared output tree, no post-hoc provenance edit.

## Source identity (pinned before compilation)

| Side | Commit | Git tree | Tracked-manifest SHA-256 | Worktree |
|---|---|---|---|---|
| Reference | `c948725a517ba3476d31c5811de8da7b3aa8bfa8` | `61af670dbe05eb1a3f6f07927400cac017fbbc90` | `91f2178229f337aad4dc65aeaf7aefa6121dd25fc18abd6217b1f1d4303f8e04` | clean |
| Candidate | `c1dba860f053918bcc9868ce5473b16d41ec2417` | `eca24db0214da0a3fce59d885a556d3b64693a60` | `a9d3857412e7a105be81bfb6a7be5c10f9df17d8d853efa6902aced973434974` | clean |

The candidate sidecar `replay-source-identity.json` emitted by the run declares
`CLEAN_VERIFIED`, the same commit, tree and manifest digest as the independent Python
recomputation (`scripts/source_manifest.py`, which does not import the Kotlin producer).
The reference predates the v2 sidecar; it is admitted through CLI-pinned expected
revision/tree/manifest supplied independently (external admission receipt), and its CSV
is unchanged.

## Runs

| Run | Reference | Candidate | Comparator |
|---|---|---|---|
| **Full 14-case corpus** | exit 0, 217 files, 7.2 GiB | exit 0, 218 files (217 science + v2 sidecar), 7.2 GiB | **EQUIVALENT, exit 0**, `differences=[]` |
| Gzip single case `24301:27905:28079` | exit 0, 61 files | exit 0, 62 files (incl. sidecar) | EQUIVALENT, exit 0 |
| Lake-61 case `24301:26505:26679` | covered by the full corpus | covered by the full corpus | both sides keep `INCOMPLETE_MEASUREMENT_SCOPE` |

Full comparison receipt `raw/comparisons/cmp-full.json`: 217 reference files,
218 candidate files, `optional_absent = ["replay-source-identity.json: present only in
candidate (declared optional)"]`, `sidecars_validated = ["replay-source-identity.json"]`,
provenance admission PASS for both sides, zero differences. Every CSV/TSV row schema,
every deterministic cell, all gzip-decoded streams and all decoded PNG pixels are
compared by the repaired fail-closed comparator; only declared volatile columns
(`elapsed_ms`, `heap_used_bytes`, `dependency_closure_ms`) and the admitted provenance
columns may differ, and provenance columns are excluded only after per-side admission.

Lake-61 evidence: in both trees `spillway-validation.csv` and
`spillway-measurement-validation.csv` have 36 rows for case `24301:26505:26679`, all
`INCOMPLETE_MEASUREMENT_SCOPE`, and the failure-inventory gates are identical
(`actual outlet measurement -> INCOMPLETE_MEASUREMENT_SCOPE`, plus the same auxiliary
and terrain-threshold rows). The earlier pre-fix `INDEPENDENT_MEASUREMENT_UNAVAILABLE` /
`OUTLET_NOT_LOCAL` values are gone.

## Provenance history

- An earlier candidate full attempt was interrupted by an environment restart and left
  an incomplete tree (142 files, no sidecar) while its recorded exit said 0. It was
  discarded; an incomplete tree is never treated as a pass. The successful rerun
  required exit 0 **and** 218 files before comparison was allowed.
- The historical 5.4.2 pair (both trees declaring `c948725` after a cherry-pick) was
  independently revalidated with the repaired comparator; see
  `research-artifact-comparison.md`.
- The fresh reference was also compared to the historical 5.4.2 baseline tree:
  EQUIVALENT, confirming the new reference reproduces the historical baseline science.
