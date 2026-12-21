# Reproduction

Workspace used during this phase (task-owned, outside the owner worktree):
`~/.codex/worktrees/phase3b4a543/{impl,ref-c948725,ref-1790b30,ref-51c863a,work}`.
Scripts are under `work/scripts`, receipts under `work/receipts`, logs under `work/logs`.

## Implementation

```
git worktree add ~/.codex/worktrees/phase3b4a543/impl phase3b4a543-impl
# commits: 33f4f222 (source identity v2 + comparator admission), c1dba860 (row-width fix)
```

## Comparator

```
python3 -m unittest discover -s tools/research/tests -v          # 31 tests
git show ecc5450:tools/research/compare_artifacts.py > probes/compare_artifacts-original.py
python3 work/probes/run_probes.py <comparator> <policy> <receipt.json> [...]
```

## D-infinity raw-bit

```
cp work/harness/DInfinityRawBitObservationTest.kt \
   core/src/researchTest/kotlin/com/dungeonMaster/terrainresearch/
./gradlew :core:researchTest --tests "*DInfinityRawBitObservationTest*" --no-daemon --console plain
# then move core/dinf-rawbit-observations.txt out and remove the overlay
```

## Legacy

```
cp research/reports/phase3b4a51/raw/legacy-harness/LegacyCrossRevisionHarnessTest.kt \
   core/src/researchTest/kotlin/com/dungeonMaster/terrainresearch/
./gradlew :core:researchTest --tests "*LegacyCrossRevisionHarnessTest*" --no-daemon --console plain
```

## Replay

```
./gradlew :core:terrainHierarchyPhase3A2bReplay --args="<out-dir>" --no-daemon --console plain
./gradlew :core:terrainHierarchyPhase3A2bReplay -PcompressedResearchArtifacts=true --args="<out-dir> 24301:27905:28079" --no-daemon --console plain
python3 work/scripts/compare_replay.py <ref-dir> <cand-dir> <receipt.json>
```

## Phase 2B

```
./gradlew :core:terrainNoiseResearch -PresearchArgs="--id=noise-phase-2b-regen --count=200 --pilot=false --png=false --out=<dir>" --no-daemon --console plain
# stage evaluation-seeds.csv and the five metric CSVs into core/build/terrain-research/noise-phase-2b of each worktree
./gradlew :core:terrainPhase2BCompatibility -PresearchArgs="--out=<out>" --no-daemon --console plain
```

## Final gates

```
zsh work/scripts/run_final_gates.sh        # detekt, functional, architecture, tool self-tests, root check
python3 work/scripts/junit_inventory.py core/build <out.json> test researchTest
```
