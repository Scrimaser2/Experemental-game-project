#!/bin/zsh
# Full clean-revision Replay qualification: reference c948725 then candidate c1dba86.
set -u
BASE=$HOME/.codex/worktrees/phase3b4a543/work
mkdir -p "$BASE/runs" "$BASE/logs" "$BASE/receipts"
rm -rf "$BASE/runs/full-ref" "$BASE/runs/full-cand"
cd "$HOME/.codex/worktrees/phase3b4a543/ref-c948725" || exit 9
./gradlew :core:terrainHierarchyPhase3A2bReplay --args="$BASE/runs/full-ref" --no-daemon --console plain > "$BASE/logs/full-ref.log" 2>&1
echo "FULL_REF_EXIT=$?" >> "$BASE/logs/full-replay-summary.txt"
cd "$HOME/.codex/worktrees/phase3b4a543/impl" || exit 9
./gradlew :core:terrainHierarchyPhase3A2bReplay --args="$BASE/runs/full-cand" --no-daemon --console plain > "$BASE/logs/full-cand.log" 2>&1
echo "FULL_CAND_EXIT=$?" >> "$BASE/logs/full-replay-summary.txt"
python3 "$BASE/scripts/compare_replay.py" "$BASE/runs/full-ref" "$BASE/runs/full-cand" "$BASE/receipts/cmp-full.json" >> "$BASE/logs/full-replay-summary.txt" 2>&1
echo "FULL_CMP_EXIT=$?" >> "$BASE/logs/full-replay-summary.txt"
echo DONE >> "$BASE/logs/full-replay-summary.txt"
