# Source admission and provenance contract (AUD-543-01)

Date: 2026-12-21. Source: `tools/research/compare_artifacts.py` at `c1dba86`
(blob `03e69feac957cc23a9fa63d8ccd8d9a6f2f3c0b7`), repaired in this phase.

## Findings reproduced on the exact original blob

The original comparator and Replay policy were extracted from Git, never from the
repaired worktree, and the nine P01–P09 fixtures were executed against them. Raw
command lines, stdout, stderr, exits and receipts are in `raw/probes/probe-receipts.json`.

| ID | Original exit | Repaired exit | Original defect | Repaired reason |
|---|---:|---:|---|---|
| P01 | 0 | 0 | positive distinct identities accepted | accepted; admission PASS |
| P02 | 0 | 2 | no checkpoint in either tree: mandatory checkpoint/sidecar checks skipped | missing checkpoint per side |
| P03 | 0 | 2 | sidecar alone accepted without a checkpoint | missing checkpoint per side |
| P04 | 0 | 2 | empty sidecar + arbitrary tree accepted with revisions only | independent tree/manifest pins are mandatory |
| P05 | 2 | 2 | pinned empty sidecar rejected (negative control retained) | tree mismatch / nonempty file list required |
| P06 | 0 | 1 | one-sided short non-legacy row padded by the generic legacy rule | candidate short row rejected by width validation |
| P07 | 0 | 1 | both short non-legacy rows padded | invalid width rejected |
| P08 | 0 | 2 | `provenance_columns` skipped a deterministic `status` column with no admission | policy rejects an unbound provenance column |
| P09 | 0 | 2 | invalid `source_scope` and `worktree_status_sha256` accepted | strict v2 metadata validation |

These probes are tool controls with toy inputs; they do not prove that any prior
scientific artifact was corrupted. Existing C-AUD-01…08 and CMP01…26 controls are
retained (CMP04/05 were migrated only where the old policy had no admission block;
their intent and IDs are unchanged).

## Repaired semantics

Admission is evaluated independently for **each side** over that side's complete
inventory, before any common-file comparison:

- exactly one checkpoint file matching `file_pattern` per side (configurable
  cardinality; duplicates reject);
- at most one sidecar matching `sidecar_pattern`, at the canonical location (same
  directory as the checkpoint); required sides must have it, duplicates or a nested
  unrelated sidecar reject;
- checkpoint rows are full-width, nonempty, single-revision, and the revision equals
  the side-specific CLI pin; transfer ids are nonempty and unique;
- when a corpus file (`transit-replay.csv`) exists, its unique `transfer_id` scope
  must equal the checkpoint transfer scope (full corpus = 14 cases, gzip = 1 case);
- the legacy fingerprint must be lowercase 64-hex and, when a sidecar exists, equal
  the sidecar's `legacy_dirty_worktree_fingerprint`. Without a sidecar it is reported
  as `FORMAT_ONLY` unless an external legacy pin is supplied (`MATCHED_EXTERNAL_PIN`);
  it is never relabelled v2;
- a missing checkpoint is an error even when it is missing on both sides.

A qualifying admission requires `revision`, `tree` and `source_manifest_sha256` pins
for **both** sides on the command line: optional pins can never make a qualifying run
PASS. The reference side may be a legacy external identity with no sidecar; its
commit/tree/manifest are then independent external pins.

### v2 sidecar validation

The exact twelve-field protocol is validated: `schema`, `schema_version`, `commit`,
`tree`, `clean`, `source_identity_status`, `source_scope`,
`source_manifest_sha256`, `file_count`, `worktree_status_sha256`,
`legacy_dirty_worktree_fingerprint`, `files`. Unknown or missing fields reject.
Additionally:

- commit/tree are lowercase 40-hex and must match independent pins;
- `source_scope` must be the canonical expected token (`git-tracked-all-v1`);
- `clean` must be the literal `true` and the status `CLEAN_VERIFIED`;
- `worktree_status_sha256` must equal SHA-256 of the empty porcelain status for a
  clean worktree;
- `files` is nonempty, unique, canonically ordered by UTF-8 bytes, with no absolute
  path, backslash, NUL, empty, `.` or `..` segment; sizes are nonnegative integers
  (booleans excluded) and digests are lowercase SHA-256;
- `file_count` is an integer (booleans excluded) equal to the real list length;
- the canonical manifest digest is recomputed and must equal both the declared and
  the externally pinned value.

### Receipt and qualification

The run receipt reports the admission mode, per-side checkpoint/sidecar paths, row
and corpus counts, identity class (`V2_SIDECAR`, `LEGACY_EXTERNAL_PINNED`,
`DIAGNOSTIC_UNPINNED`), legacy fingerprint status, validated sidecar fields, policy
SHA-256, `raw_byte_differences`, normalized `differences` and an explicit
`qualification_status` (`QUALIFIED`, `NOT_QUALIFIED`, `NOT_APPLICABLE`). A diagnostic
historical revalidation prints `EQUIVALENT (DIAGNOSTIC: NOT QUALIFIED)` and can never
be counted as a clean PASS. Failed runs delete a stale `--out` receipt.

### Policy migration

The registered Replay policy migrated from the generic
`legacy_insert_empty_before_column` rule key to a versioned top-level
`legacy_row_adapter` (see `legacy-row-adapter-contract.md`). All five registered
policies validate under the new schema; the old rule key is now an unknown key and is
rejected.

## Trust boundary

The comparator verifies metadata consistency and independent pins; it is not a
cryptographic attestation against a malicious machine. Actual tracked files and the
real clean status are checked by the external verifier (`source_manifest.py`) and by
`ReplayProvenance.capture`, which is itself fail-closed on Git command failure
(AUD-543-03). Ignored/build-relevant inputs, Gradle arguments/version and execution
identity are pinned separately in the run receipts.
