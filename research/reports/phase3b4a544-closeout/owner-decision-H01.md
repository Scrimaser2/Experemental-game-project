# H01: owner decision required (no silent waiver)

Date: 2026-12-21. Status: **OWNER_DECISION_PENDING**. This block did not change any
other work; the four executable campaigns and the Replay/Legacy revalidations ran
independently of it.

## The question

The authentic 200-seed Phase 2B archive (contemporaneous hashes/manifest, ordered
200 seed IDs, seed CSV + five metrics files) is required to authenticate the
historical Phase 2B baseline. It is not present in the repository or on the checked
local paths (searched `~/Desktop`, `~/Downloads`, `~/.codex` and home-directory
archive names; nothing authentic was found). The current characterization at
`1790b30` is a valid reconstruction for current comparison but does not
authenticate the past.

## Owner options (exactly one needed)

- **A - provide the archive.** If it appears, it is admitted only after checking
  contemporaneous hashes, the ordered 200 seed IDs, the six original files and the
  historic manifest - not just its name.
- **B - approve a prospective baseline.** The reconstructed `1790b30` inputs become
  the fixed baseline under a new scientific contract. The historical gate becomes
  `OWNER_WAIVED_HISTORICAL` / `SUPERSEDED`, never `AUTHENTICATED` or `PASS`.
- **C - leave the historical gate blocked.** Current science qualification
  continues; original Phase 5.4 remains PARTIAL.

Recommendation if the original archive is truly lost: **B**. A recommendation is
not an agreement; no waiver has been applied in this phase.

## Current facts kept

- Reconstructed input `evaluation-seeds.csv` SHA-256
  `901e8672e0f6dbae4d9587ff3bcaa00be7cc37344eed85d59b22fc58248967ff`, exact
  source order `i*7919+17` with the last seed replaced by 24301.
- 350,017 checks, 0 failures; scientific CSVs byte-identical between reference and
  candidate; reference process exits 1 after writing the rows because of a stale
  post-processing path (preserved, not counted as PASS).
- H01 is an external historical qualification, separate from F11 and separate from
  the current executable science.
