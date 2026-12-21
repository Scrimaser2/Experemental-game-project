#!/bin/zsh
# 200-seed A-F Phase 2B archive regeneration on the independent pre-5.4 reference.
set -u
BASE=$HOME/.codex/worktrees/phase3b4a543/work
mkdir -p "$BASE/runs" "$BASE/logs"
rm -rf "$BASE/runs/noise-phase-2b-regen"
cd "$HOME/.codex/worktrees/phase3b4a543/ref-1790b30" || exit 9
./gradlew :core:terrainNoiseResearch -PresearchArgs="--id=noise-phase-2b-regen --count=200 --pilot=false --png=false --out=$BASE/runs/noise-phase-2b-regen" --no-daemon --console plain > "$BASE/logs/noise-regen.log" 2>&1
echo "NOISE_REGEN_EXIT=$?" >> "$BASE/logs/noise-regen-summary.txt"
echo DONE >> "$BASE/logs/noise-regen-summary.txt"
