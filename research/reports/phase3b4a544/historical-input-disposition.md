# Historical input disposition (H01, external)

Date: 2026-12-21. This is an external historical gate, separate from current
scientific characterization.

## Phase 2B historical archive: BLOCKED_INPUT / HISTORICAL_AUTHENTICATION_UNPROVED

5.4.3 searched the owner build directories, worktrees and Git history. Only a
two-seed old directory was found, which does not match the required 200-seed
lineage and is therefore not authentic. The required artifact is the original
200-seed Phase 2B archive (evaluation seed list plus the five metric CSVs and its
historical manifest), with original hashes; it is not in the repository or any
searched location.

What exists instead is a reconstructed campaign at `1790b30` from source-defined
200 ordered IDs, default six variants A–F and 24 calibration seeds
(`phase2b-current-characterization.md`). Its scientific compatibility is exact but
it is not proof of historical identity.

Owner decision requested once (no waiver is implied):
- **A**: provide the authentic original archive and matching historical hashes;
- **B**: explicitly approve a prospective new baseline (recorded decision/date),
  which marks the historical criterion waived/superseded rather than PASS;
- **C**: no archive and no approval: the criterion stays BLOCKED and the original
  Phase 5.4 parent remains PARTIAL.

Status: `OWNER_DECISION_PENDING` (option C condition holds until a decision).

## Other historical references

- D-infinity pre-5.4 reference `1790b30` and Legacy historical reference
  `51c863a` are real Git revisions available locally; their evidence is verified in
  `dinf-qualification-carry-or-rerun.md` and `legacy-cross-revision.md`.
- Replay reference `c948725` is a real Git revision and the clean pre-decomposition
  reference.
