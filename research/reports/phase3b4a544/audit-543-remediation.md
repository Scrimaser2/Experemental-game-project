# AUD-543 remediation

Date: 2026-12-21. Base: `8915914` (5.4.3 final evidence). Task worktree:
`~/.codex/worktrees/phase3b4a544/impl`, branch `phase3b4a544-impl`.

## AUD-543-01: mandatory provenance admission

Reproduced on the exact original Git blobs (comparator blob
`03e69feac957cc23a9fa63d8ccd8d9a6f2f3c0b7`, Replay policy blob
`479aa6affddeae39a8edcdfaeb51ac8d4375f2a2`). Nine synthetic probes P01–P09
reproduced the documented original exits (7 false accepts, P05 was already
rejected). The four root causes were: admission only inside the common-file
intersection; optional tree/manifest pins; no `source_scope`/`worktree_status_sha256`
validation; unbound `provenance_columns` skipping science.

Repair: per-side admission before comparison, mandatory external pins for a
qualifying run, strict 12-field v2 validation, corpus/transfer scope cross-check,
provenance-column binding, explicit diagnostic mode, per-side admission receipt and
`qualification_status`. Details and the probe table:
`source-admission-and-provenance-contract.md`. Location controls:
`comparator-negative-controls.md`.

## AUD-543-02: narrow LAKE_SOURCE_PARENT alignment

The generic `legacy_insert_empty_before_column` rule normalized any short row on any
row kind in both trees. It is replaced by a versioned, directional adapter limited to
the named file, `LAKE_SOURCE_PARENT` rows, explicitly eligible historical revisions
and a width of exactly `expected_width - 1`; non-eligible sides must be exact width.
The producer fix is kept. Details: `legacy-row-adapter-contract.md`.

## AUD-543-03: producer failure semantics and durable tooling

`ReplayProvenance.capture` used `git(...) ?: ""` and `?: emptyList()` with
`complete = root != null`, so a failed `status`/`ls-files`/`rev-parse` could be
reported as `CLEAN_VERIFIED`. Repaired in
`core/src/research/kotlin/com/dungeonMaster/terrainresearch/ReplayProvenance.kt`:

- typed `ReplayGitResult.Success/Failure` per command through a narrow `ReplayGit`
  test seam; production `SystemReplayGit` keeps the same ProcessBuilder invocation;
- any failed/malformed `rev-parse HEAD`, `HEAD^{tree}`, `status` or `ls-files`, an
  empty tracked inventory, or an unreadable/symlink tracked file yields
  `NOT_VERIFIED`, never `CLEAN_VERIFIED`;
- a dirty valid worktree stays `DIRTY`; a clean valid one is `CLEAN_VERIFIED`;
- canonical path ordering is unsigned UTF-8 byte order, matching the Python verifier
  (the previous Kotlin `String` order is UTF-16 code-unit order and differs for
  non-BMP paths).

Tests: `ReplayProvenanceCaptureTest` (9 tests) covers root failure, status failure
versus clean empty output, tracked failure versus empty output, malformed
revision/tree, missing/unreadable/symlink files, a real temp-repo tracked collaborator
mutation with before/after status preservation, an independent Python canonical
digest, and UTF-8 versus UTF-16 ordering. The legacy fingerprint algorithm is
unchanged.

Previously referenced verification scripts were recovered from the 5.4.3 task work
directory and stored with hashes in `verification-scripts/SHA256SUMS`. Their content
hash is recorded now; no earlier hash record exists to claim an independent match,
so they are labelled recovered task-work copies, not newly invented originals.

## AUD-543-04: evidence repair

New cumulative supplement in this directory. Historical Q rows were recomputed from
the 5.4.3 table: **13 PASS / 7 PARTIAL** (Q06, Q07, Q10, Q11, Q12, Q14, Q19), not the
prose 11/9. The old A crosswalk has 5 PASS / 17 PARTIAL and stale pending entries; the
current crosswalk is regenerated in `original-phase54-acceptance-crosswalk.md`.
Old reports are not modified.
