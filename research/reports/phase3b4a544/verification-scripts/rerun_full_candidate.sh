#!/bin/zsh
# Rerun the candidate full Replay (previous attempt was interrupted with an incomplete tree)
# and compare against the completed clean reference tree.
set -u
BASE=$HOME/.codex/worktrees/phase3b4a543/work
cd "$HOME/.codex/worktrees/phase3b4a543/impl" || exit 9
rm -rf "$BASE/runs/full-cand"
./gradlew :core:terrainHierarchyPhase3A2bReplay --args="$BASE/runs/full-cand" --no-daemon --console plain > "$BASE/logs/full-cand2.log" 2>&1
CAND_EXIT=$?
COUNT=$(ls "$BASE/runs/full-cand" | wc -l | tr -d ' ')
{
  echo "FULL_CAND_EXIT=$CAND_EXIT"
  echo "FULL_CAND_FILES=$COUNT"
} >> "$BASE/logs/full-replay2-summary.txt"
if [ "$CAND_EXIT" -ne 0 ] || [ "$COUNT" -ne 218 ]; then
  echo "CANDIDATE INCOMPLETE - not comparing" >> "$BASE/logs/full-replay2-summary.txt"
  exit 1
fi
/usr/bin/python3 "$BASE/scripts/compare_replay.py" "$BASE/runs/full-ref" "$BASE/runs/full-cand" "$BASE/receipts/cmp-full.json" >> "$BASE/logs/full-replay2-summary.txt" 2>&1
echo "FULL_CMP_EXIT=$?" >> "$BASE/logs/full-replay2-summary.txt"
echo DONE >> "$BASE/logs/full-replay2-summary.txt"
