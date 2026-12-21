# Replay provenance contract (AUD-542-01)

## Reproduced defect

`ReplayProvenance` at `7c327f9` hashed four fixed paths in order, content only when
the path is a file. Independent inventory of the current worktree:

| Historical path | Exists |
|---|---|
| `core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalLakeShoreline.kt` | no |
| `core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalTerrainGenerator.kt` | no |
| `core/src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt` | no |
| `core/src/main/kotlin/com/dungeonMaster/terrainresearch/IndependentLakeWaterBalance.kt` | yes |

The entrypoint and its 25 collaborators live under `core/src/research`, so a one-file
mutation in any Replay collaborator leaves the legacy digest unchanged. This is
demonstrated without the full Kotlin producer by the retained Kotlin control
`legacy fingerprint ignores replay collaborators but tracks its fixed paths`
(`ReplayDecompositionCharacterizationTest`): a `ReplayDriver.kt` content change does
not change the legacy digest while a change to a covered fixed path does. A full
mutation experiment of the real producer was not rerun after the external deletion of
the task work directory; the producer-level property is the one above, and the new
contract is tested both in Kotlin and independently in Python.

## Versioned identity (commit `33f4f222`)

`ReplayProvenance` now captures, in addition to the unchanged legacy fields:

- `commit` (`git rev-parse HEAD`) and `tree` (`HEAD^{tree}`);
- `clean` / `source_identity_status`: `CLEAN_VERIFIED` only when
  `git status --porcelain=v1 --untracked-files=all` is empty and every tracked file was
  readable; `DIRTY` when tracked/untracked changes exist; `NOT_VERIFIED` when Git or a
  tracked file is unavailable (never silently treated as clean);
- the complete tracked source scope `git-tracked-all-v1` (`git ls-files -z --full-name`),
  per file size and SHA-256, with symlinks rejected;
- `source_manifest_sha256`, a canonical manifest digest: entries sorted by path,
  framed as path UTF-8, 0x00, decimal size, 0x00, raw SHA-256 bytes, LF;
- `worktree_status_sha256` of the porcelain status text.

The Replay driver writes `replay-source-identity.json` next to the artifacts after
publication. The historical `schema_version,source_revision,dirty_worktree_fingerprint,
…` checkpoint columns are unchanged and still emitted; the legacy fingerprint is
explicitly legacy semantics and is not presented as a complete identity. The
scientific `input_fingerprint` meaning is untouched.

## Independent verification

`work/scripts/source_manifest.py` recomputes commit, tree, cleanliness and the manifest
digest in Python without importing the Kotlin producer. For the final candidate
`c1dba86` the independently computed value is
`a9d3857412e7a105be81bfb6a7be5c10f9df17d8d853efa6902aced973434974`; the Kotlin sidecar
emitted by an actual Replay run declares the same value (verified by the comparator's
sidecar admission). The reference `c948725` independently computes
`91f2178229f337aad4dc65aeaf7aefa6121dd25fc18abd6217b1f1d4303f8e04`.

## Trust boundary

This establishes local reproducibility and per-side admission, not cryptographic
attestation against a malicious machine.

## Historical compatibility

The historical reference `c948725` keeps its original `source_revision` and legacy
fingerprint output. Its admission receipt is external (the pinned expected revision on
the comparator CLI) and its fingerprint is marked legacy; it is never required to
natively emit v2 and its CSV is never rewritten.

## Negative controls

- Wrong expected revision, swapped sides, forged revision token, `UNKNOWN_REVISION`:
  rejected (`CMP18`, `CMP21`).
- Correct-looking revision with wrong manifest digest, missing sidecar, dirty sidecar:
  rejected (`CMP21`).
- Different correct clean revisions are accepted as distinct provenance (`CMP17`).
- Covered-file order cannot influence the digest (Kotlin control + `CMP17` helper).
