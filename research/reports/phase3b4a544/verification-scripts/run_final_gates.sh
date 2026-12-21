#!/bin/zsh
# Final gates on the exact final implementation (run in the impl worktree after all campaigns).
set -u
BASE=$HOME/.codex/worktrees/phase3b4a543/work
mkdir -p "$BASE/gates" "$BASE/logs"
cd "$HOME/.codex/worktrees/phase3b4a543/impl" || exit 9
{
./gradlew :core:detektMain :core:detektResearch :core:detekt :research:detekt :rendering:detekt :lwjgl3:detekt :android:detekt --rerun-tasks --continue --no-daemon --console plain > "$BASE/gates/detekt.log" 2>&1
echo "DETEKT_EXIT=$?"
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test :android:compileDebugKotlin :android:compileReleaseKotlin --rerun-tasks --continue --no-daemon --console plain > "$BASE/gates/functional.log" 2>&1
echo "FUNCTIONAL_EXIT=$?"
./gradlew architectureCheck --rerun-tasks --continue --no-daemon --console plain > "$BASE/gates/architecture.log" 2>&1
echo "ARCH_EXIT=$?"
python3 -m unittest discover -s tools/architecture/tests -v > "$BASE/gates/tool-arch.log" 2>&1
echo "TOOL_ARCH_EXIT=$?"
python3 -m unittest discover -s benchmarks/tests -v > "$BASE/gates/tool-bench.log" 2>&1
echo "TOOL_BENCH_EXIT=$?"
python3 -m unittest discover -s tools/research/tests -v > "$BASE/gates/tool-research.log" 2>&1
echo "TOOL_RESEARCH_EXIT=$?"
./gradlew check --continue --no-daemon --console plain > "$BASE/gates/root-check.log" 2>&1
echo "ROOT_CHECK_EXIT=$?"
} >> "$BASE/gates/summary.txt" 2>&1
echo DONE >> "$BASE/gates/summary.txt"
