#!/bin/zsh
# Fresh final gates on the exact final implementation of Phase 3B.4a.5.4.4.
# Run inside the task worktree after the implementation commit; evidence dir is in-repo.
set -u
cd "$HOME/.codex/worktrees/phase3b4a544/impl" || exit 9
BASE=research/reports/phase3b4a544
mkdir -p "$BASE/raw/logs" "$BASE/raw/junit"
SUMMARY="$BASE/raw/logs/gates-summary.txt"
: > "$SUMMARY"
{
echo "HOST=$(uname -srm)"
echo "GRADLE=$($PWD/gradlew --version 2>/dev/null | grep -E '^Gradle ' | head -1)"
echo "JAVA=$($PWD/gradlew --version 2>/dev/null | grep -E '^JVM:' | head -1)"
echo "DATE=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
./gradlew :core:detektMain :core:detektResearch :core:detekt :research:detekt :rendering:detekt :lwjgl3:detekt :android:detekt --rerun-tasks --continue --no-daemon --console plain > "$BASE/raw/logs/detekt.log" 2>&1
echo "DETEKT_EXIT=$?"
./gradlew :core:test :core:researchTest :rendering:test :lwjgl3:test :android:compileDebugKotlin :android:compileReleaseKotlin --rerun-tasks --continue --no-daemon --console plain > "$BASE/raw/logs/functional.log" 2>&1
echo "FUNCTIONAL_EXIT=$?"
./gradlew architectureCheck --rerun-tasks --continue --no-daemon --console plain > "$BASE/raw/logs/architecture.log" 2>&1
echo "ARCH_EXIT=$?"
python3 -m unittest discover -s tools/architecture/tests -v > "$BASE/raw/logs/tool-architecture.log" 2>&1
echo "TOOL_ARCH_EXIT=$?"
python3 -m unittest discover -s benchmarks/tests -v > "$BASE/raw/logs/tool-benchmarks.log" 2>&1
echo "TOOL_BENCH_EXIT=$?"
python3 -m unittest discover -s tools/research/tests -v > "$BASE/raw/logs/tool-research.log" 2>&1
echo "TOOL_RESEARCH_EXIT=$?"
./gradlew check --continue --no-daemon --console plain > "$BASE/raw/logs/root-check.log" 2>&1
echo "ROOT_CHECK_EXIT=$?"
python3 "$BASE/verification-scripts/junit_inventory.py" core/build "$BASE/raw/junit/core.json" test researchTest
python3 "$BASE/verification-scripts/junit_inventory.py" rendering/build "$BASE/raw/junit/rendering.json" test
python3 "$BASE/verification-scripts/junit_inventory.py" lwjgl3/build "$BASE/raw/junit/lwjgl3.json" test
echo "DONE"
} >> "$SUMMARY" 2>&1
