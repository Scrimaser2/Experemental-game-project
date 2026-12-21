#!/bin/zsh
# Gzip-mode Replay pair on clean revisions for the single case, then compare.
set -u
BASE=$HOME/.codex/worktrees/phase3b4a543/work
rm -rf "$BASE/runs/gzip-ref" "$BASE/runs/gzip-cand"
cd "$HOME/.codex/worktrees/phase3b4a543/ref-c948725" || exit 9
./gradlew :core:terrainHierarchyPhase3A2bReplay -PcompressedResearchArtifacts=true --args="$BASE/runs/gzip-ref 24301:27905:28079" --no-daemon --console plain > "$BASE/logs/gzip-ref.log" 2>&1
echo "GZIP_REF_EXIT=$?" >> "$BASE/logs/gzip-summary.txt"
cd "$HOME/.codex/worktrees/phase3b4a543/impl" || exit 9
./gradlew :core:terrainHierarchyPhase3A2bReplay -PcompressedResearchArtifacts=true --args="$BASE/runs/gzip-cand 24301:27905:28079" --no-daemon --console plain > "$BASE/logs/gzip-cand.log" 2>&1
echo "GZIP_CAND_EXIT=$?" >> "$BASE/logs/gzip-summary.txt"
/usr/bin/python3 "$BASE/scripts/compare_replay.py" "$BASE/runs/gzip-ref" "$BASE/runs/gzip-cand" "$BASE/receipts/cmp-gzip.json" >> "$BASE/logs/gzip-summary.txt" 2>&1
echo "GZIP_CMP_EXIT=$?" >> "$BASE/logs/gzip-summary.txt"
echo DONE >> "$BASE/logs/gzip-summary.txt"
