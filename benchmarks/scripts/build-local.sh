#!/usr/bin/env bash
set -euo pipefail
usage() { echo 'usage: build-local.sh --platform linux/amd64|linux/arm64 --jdk-archive FILE [--worktree-prefix PREFIX]' >&2; }
platform= jdk_archive= worktree_prefix=
worktree_root=/Users/redcollar/.codex/worktrees/phase3b4a41b3/rpg
artifacts_root=
while (($#)); do
  case "$1" in
    --platform) (($# >= 2)) || { usage; exit 2; }; platform=$2; shift 2 ;;
    --jdk-archive) (($# >= 2)) || { usage; exit 2; }; jdk_archive=$2; shift 2 ;;
    --worktree-prefix) (($# >= 2)) || { usage; exit 2; }; worktree_prefix=$2; shift 2 ;;
    --worktree-root) (($# >= 2)) || { usage; exit 2; }; worktree_root=$2; shift 2 ;;
    --artifacts-root) (($# >= 2)) || { usage; exit 2; }; artifacts_root=$2; shift 2 ;;
    *) usage; exit 2 ;;
  esac
done
[[ $platform == linux/amd64 || $platform == linux/arm64 ]] || { usage; exit 2; }
[[ -f $jdk_archive ]] || { echo 'Pass the target-native Corretto 23.0.2 JDK archive.' >&2; exit 2; }
root=$(git -C "$(dirname "$0")/../.." rev-parse --show-toplevel)
cd "$root"
artifacts_root=${artifacts_root:-$root/research/build/artifacts/phase3b4a41b3}
mkdir -p "$artifacts_root/logs" "$worktree_root"
if [[ -z ${JAVA_HOME:-} && $(uname -s) == Darwin ]]; then JAVA_HOME=$(/usr/libexec/java_home -v 23.0.2 2>/dev/null || true); fi
[[ -x ${JAVA_HOME:-}/bin/java ]] || { echo 'Set JAVA_HOME to local Amazon Corretto 23.0.2.' >&2; exit 1; }
export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"
version=$(java -version 2>&1)
[[ $version == *'23.0.2'* && $version == *'Corretto'* ]] || { echo "Expected Amazon Corretto 23.0.2; got: $version" >&2; exit 1; }
created_utc=$(date -u +%Y%m%dT%H%M%SZ)
harness="$root/core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt"
# Benchmark harness identity scope v2: SHA-256 over "<path>\0<len>\0<file-sha256>\n" lines
# for the sorted protocol source closure (see Phase3A4bBenchmarkSupport.kt HARNESS_FILES).
harness_sha=$(python3 - "$root" <<'PY'
import hashlib, pathlib, sys
root = pathlib.Path(sys.argv[1])
files = sorted([
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bBenchmarkEvidence.kt",
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bBenchmarkSupport.kt",
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bHarnessIdentity.kt",
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt",
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ResearchArtifactExport.kt",
])
lines = []
for rel in files:
    data = (root / rel).read_bytes()
    lines.append(f"{rel}\0{len(data)}\0{hashlib.sha256(data).hexdigest()}\n")
print(hashlib.sha256("".join(lines).encode("utf-8")).hexdigest())
PY
)
release_id="rpg-benchmark-phase3b4a41b3-${created_utc}-${harness_sha:0:12}"
stage="$artifacts_root/$release_id"
[[ ! -e $stage ]] || { echo "release stage already exists: $stage" >&2; exit 1; }
mkdir -p "$stage/revisions" "$stage/runtime" "$stage/profiles" "$stage/scripts" "$stage/schemas"
cp "$root/benchmarks/profiles/regional-routing.json" "$stage/profiles/"
cp "$root/benchmarks/execution-protocol.json" "$stage/"
cp "$root/benchmarks/README.md" "$stage/README.md"
cp "$root/benchmarks/schemas/"*.json "$stage/schemas/"
for script in collect-telemetry.sh host-preflight.sh run-native.sh package-results.sh; do cp "$root/benchmarks/scripts/$script" "$stage/scripts/"; done
cp "$jdk_archive" "$stage/runtime/amazon-corretto-23.0.2.7.1-linux-x64.tar.gz"
for role in A B C; do
  case "$role" in
    A) revision=1cda2f3f971046b155b29a137e386b7f55fd5db5 ;;
    B) revision=225387939ac40d6a95321e5d8b4088a786a26f89 ;;
    C) revision=08661c4dc1f9e730826fab9a6a65d7560fe43e43 ;;
  esac
  prefix=${worktree_prefix:-$release_id}
  worktree="$worktree_root/$prefix-$role"
  if [[ -e $worktree ]]; then
    current_revision=$(git -C "$worktree" rev-parse HEAD)
    [[ $current_revision == "$revision" ]] || { echo "worktree revision mismatch: $worktree" >&2; exit 1; }
  else
    git worktree add --detach "$worktree" "$revision"
  fi
  python3 - "$worktree/gradle/gradle-daemon-jvm.properties" "$harness" "$worktree/core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt" <<'PY'
import pathlib, sys
criteria, source, destination = map(pathlib.Path, sys.argv[1:])
lines = criteria.read_text().splitlines()
for index, line in enumerate(lines):
    if line.startswith("toolchainVersion="):
        lines[index] = "toolchainVersion=23"
        break
else:
    raise SystemExit(f"missing Gradle daemon toolchain criterion: {criteria}")
criteria.write_text("\n".join(lines) + "\n")
destination.parent.mkdir(parents=True, exist_ok=True)
destination.write_bytes(source.read_bytes())
PY
  runtime="$stage/revisions/$role"
  mkdir -p "$runtime/runtime"
  (cd "$worktree" && ./gradlew -I "$root/benchmarks/scripts/export-runtime.gradle" \
    -PbenchmarkRuntimeOutput="$runtime/runtime" :core:exportBenchmarkRuntime --no-daemon --no-build-cache --console plain) \
    | tee "$artifacts_root/logs/$release_id-$role-build.log"
  python3 - "$runtime" "$role" "$revision" "$harness_sha" <<'PY'
import hashlib, json, os, pathlib, sys, zipfile
runtime, role, revision, harness = pathlib.Path(sys.argv[1]), sys.argv[2], sys.argv[3], sys.argv[4]
classes = {
 "com.dungeonMaster.geography.RegionalTerrainGenerator": "com/dungeonMaster/geography/RegionalTerrainGenerator.class",
 "com.dungeonMaster.geography.regionalstage.RegionalRoutingWorkspace": "com/dungeonMaster/geography/regionalstage/RegionalRoutingWorkspace.class",
 "com.dungeonMaster.terrainresearch.Phase3A4bRuntimeBenchmark": "com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.class",
}
entries = [runtime / "runtime" / name for name in (runtime / "runtime/classpath.txt").read_text().strip().split(os.pathsep)]
def class_hash(resource):
    for entry in entries:
        candidate = entry / resource
        if entry.is_dir() and candidate.is_file(): return hashlib.sha256(candidate.read_bytes()).hexdigest()
    return "NOT_PRESENT"
hashes = {name: class_hash(resource) for name, resource in classes.items()}
for name in ("com.dungeonMaster.geography.RegionalTerrainGenerator", "com.dungeonMaster.terrainresearch.Phase3A4bRuntimeBenchmark"):
    if hashes[name] == "NOT_PRESENT": raise SystemExit(f"required class missing for {role}: {name}")
for jar in runtime.rglob("*.jar"):
    with zipfile.ZipFile(jar) as archive:
        if any(name.endswith((".so", ".dylib", ".dll")) for name in archive.namelist()):
            raise SystemExit(f"native library in runtime artifact: {jar}")
identity = {"role": role, "revision": revision, "harness_sha256": harness, "jdk_version": "23.0.2",
            "jdk_vendor": "Amazon Corretto", "class_sha256": hashes,
            "runtime_entries": [str(path.relative_to(runtime)) for path in entries]}
(runtime / "revision.json").write_text(json.dumps(identity, indent=2) + "\n")
(runtime / "revision.properties").write_text(f"role={role}\nrevision={revision}\nharness_sha256={harness}\n")
PY
done
python3 "$root/benchmarks/scripts/package-release.py" --stage "$stage" --release-id "$release_id" --platform "$platform"
printf 'Prepared immutable direct-JVM release: %s\n' "$stage"
