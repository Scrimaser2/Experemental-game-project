#!/usr/bin/env python3
"""Run the bounded native/translated regional-routing qualification protocol."""

from __future__ import annotations

import argparse
import csv
import datetime as dt
import gzip
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time


REVISIONS = {
    "A": "1cda2f3f971046b155b29a137e386b7f55fd5db5",
    "B": "225387939ac40d6a95321e5d8b4088a786a26f89",
    "C": "08661c4dc1f9e730826fab9a6a65d7560fe43e43",
}
HARNESS_NAME = "Phase3A4bRuntimeBenchmark.kt"
JAVA_23_HOME = Path("/Users/redcollar/Library/Java/JavaVirtualMachines/corretto-23.0.2-1/Contents/Home")
JAVA_21_X86_HOME = Path("/Users/redcollar/.gradle/jdks/eclipse_adoptium-21-x86_64-os_x.2/jdk-21.0.6+7/Contents/Home")
PRIORITY_CASES = "adaptive-routing,known-unsatisfied,qualified-lake-free"
ALL_CASES = "all"
WARMUP_COUNT = 10
PERMUTATIONS = [
    ("ABC", ["A", "B", "C"]),
    ("BCA", ["B", "C", "A"]),
    ("CAB", ["C", "A", "B"]),
    ("ACB", ["A", "C", "B"]),
    ("CBA", ["C", "B", "A"]),
    ("BAC", ["B", "A", "C"]),
]


def run(command: list[str], cwd: Path | None = None, env: dict[str, str] | None = None,
        log_path: Path | None = None, check: bool = True) -> subprocess.CompletedProcess[str]:
    result = subprocess.run(command, cwd=cwd, env=env, text=True, stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, check=False)
    if log_path:
        log_path.parent.mkdir(parents=True, exist_ok=True)
        log_path.write_text(result.stdout)
    if check and result.returncode:
        raise RuntimeError(f"command failed ({result.returncode}): {' '.join(command)}\n{result.stdout[-6000:]}")
    return result


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def capture_host(path: Path) -> None:
    commands = [
        ["date", "-u", "+%Y-%m-%dT%H:%M:%SZ"],
        ["uname", "-a"],
        ["sw_vers"],
        ["sysctl", "-n", "machdep.cpu.brand_string"],
        ["sysctl", "-n", "hw.logicalcpu"],
        ["sysctl", "-n", "hw.physicalcpu"],
        ["sysctl", "-n", "hw.memsize"],
        ["sysctl", "vm.swapusage"],
        ["vm_stat"],
        ["memory_pressure"],
        ["pmset", "-g", "batt"],
        ["pmset", "-g", "custom"],
        ["pmset", "-g", "therm"],
        ["sh", "-c", "ps -Ao pid,ppid,pcpu,pmem,state,comm | sort -k3nr | head -n 25"],
    ]
    blocks = []
    for command in commands:
        result = run(command, check=False)
        blocks.append(f"$ {' '.join(command)}\n{result.stdout.strip()}\nexit={result.returncode}")
    path.write_text("\n\n".join(blocks) + "\n")


def make_env(java_home: Path) -> dict[str, str]:
    env = os.environ.copy()
    env["JAVA_HOME"] = str(java_home)
    env["PATH"] = str(java_home / "bin") + os.pathsep + env.get("PATH", "")
    return env


def patch_worktree(worktree: Path, java_home: Path, version: int) -> None:
    criteria = worktree / "gradle/gradle-daemon-jvm.properties"
    contents = criteria.read_text()
    updated = []
    for line in contents.splitlines():
        if line.startswith("toolchainVersion="):
            line = f"toolchainVersion={version}"
        updated.append(line)
    if not any(line.startswith("toolchainVersion=") for line in updated):
        raise RuntimeError(f"missing daemon toolchain criterion: {criteria}")
    criteria.write_text("\n".join(updated) + "\n")

    gradle_properties = worktree / "gradle.properties"
    props = gradle_properties.read_text()
    props += ("\n# Temporary benchmark-only runtime pin; not committed to production configuration.\n"
              "org.gradle.java.installations.auto-detect=false\n"
              "org.gradle.java.installations.auto-download=false\n"
              f"org.gradle.java.installations.paths={java_home}\n")
    gradle_properties.write_text(props)

    build_file = worktree / "core/build.gradle"
    build = build_file.read_text()
    benchmark_open = "    if (taskName == 'terrainPhase3A4bRuntimeBenchmark') {\n"
    benchmark_runtime = (
        benchmark_open
        + "      minHeapSize = '512m'\n"
        + "      maxHeapSize = '2g'\n"
        + "      jvmArgs '-XX:+UseG1GC'\n"
        + "      def jfrPath = System.getProperty('terrain.benchmark.jfr')\n"
                + "      if (jfrPath != null) jvmArgs \"-XX:StartFlightRecording=filename=${jfrPath},settings=profile,maxsize=20m,dumponexit=true\"\n"
    )
    if benchmark_open not in build:
        raise RuntimeError(f"missing benchmark task block in {build_file}")
    build = build.replace(benchmark_open, benchmark_runtime, 1)
    old_props = "'terrain.research.selection'].each { propertyName ->"
    new_props = "'terrain.research.selection', 'terrain.benchmark.warmups', 'terrain.benchmark.captureStages', 'terrain.benchmark.cases'].each { propertyName ->"
    build = build.replace(old_props, new_props)
    old_extended = "'terrain.research.selection', 'terrain.benchmark.warmups', 'terrain.benchmark.captureStages'].each { propertyName ->"
    new_extended = "'terrain.research.selection', 'terrain.benchmark.warmups', 'terrain.benchmark.captureStages', 'terrain.benchmark.cases'].each { propertyName ->"
    build = build.replace(old_extended, new_extended)
    build_file.write_text(build)


def prepare(work_root: Path, repo: Path, harness: Path) -> dict:
    marker = work_root / "prepared.json"
    if marker.exists():
        state = json.loads(marker.read_text())
        if state["harness_sha256"] != sha256(harness):
            raise RuntimeError("common harness changed after worktrees were prepared; use a new work root")
        return state
    if work_root.exists() and any(work_root.iterdir()):
        raise RuntimeError(f"work root is nonempty but has no preparation marker: {work_root}")
    work_root.mkdir(parents=True, exist_ok=True)
    clone = work_root / "repo"
    run(["git", "clone", "--shared", "--no-checkout", str(repo), str(clone)])
    worktrees = {}
    for name, revision in REVISIONS.items():
        path = work_root / f"worktree-{name}"
        run(["git", "-C", str(clone), "worktree", "add", "--detach", str(path), revision])
        worktrees[name] = path
    path = work_root / "worktree-C-x86"
    run(["git", "-C", str(clone), "worktree", "add", "--detach", str(path), REVISIONS["C"]])
    worktrees["C-x86"] = path

    for name, path in worktrees.items():
        target = path / "core/src/research/kotlin/com/dungeonMaster/terrainresearch" / HARNESS_NAME
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(harness, target)
        java_home = JAVA_21_X86_HOME if name == "C-x86" else JAVA_23_HOME
        version = 21 if name == "C-x86" else 23
        patch_worktree(path, java_home, version)

    state = {
        "repo": str(repo),
        "clone": str(clone),
        "worktrees": {key: str(value) for key, value in worktrees.items()},
        "harness_sha256": sha256(harness),
        "native_java_home": str(JAVA_23_HOME),
        "translated_java_home": str(JAVA_21_X86_HOME),
        "prepared_utc": dt.datetime.now(dt.timezone.utc).isoformat(),
    }
    marker.write_text(json.dumps(state, indent=2) + "\n")
    return state


def parse_properties(path: Path) -> dict[str, str]:
    values = {}
    for line in path.read_text().splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            values[key] = value
    return values


def check_output(output: Path, selected_cases: list[str], samples: int, expected_version: str,
                 expected_arch: str, expected_home: Path, expected_revision: str,
                 expected_class_hashes: dict[str, str] | None = None) -> None:
    required = ["runtime-environment.properties", "benchmark-summary.csv", "field-hashes.csv",
                "runtime-evidence.csv.gz", "gc-notifications.csv"]
    missing = [name for name in required if not (output / name).is_file()]
    if missing:
        raise RuntimeError(f"benchmark output missing files {missing}: {output}")
    properties = parse_properties(output / "runtime-environment.properties")
    checks = {
        "java.version": expected_version,
        "os.arch": expected_arch,
        "java.home": str(expected_home),
        "benchmark_revision": expected_revision,
        "max_heap_bytes": str(2 * 1024**3),
        "measurement_schema": "2",
        "benchmark_pipeline": "3-generate-plus-fingerprint-and-repeatability-validation",
    }
    if expected_class_hashes:
        checks.update(expected_class_hashes)
    for key, expected in checks.items():
        if properties.get(key) != expected:
            raise RuntimeError(f"runtime mismatch {key}: got {properties.get(key)!r}, expected {expected!r}")
    vm_args = properties.get("jvm_input_arguments", "")
    if "-Xms512m" not in vm_args or "-Xmx2g" not in vm_args or "-XX:+UseG1GC" not in vm_args:
        raise RuntimeError(f"benchmark JVM options are not pinned as expected: {vm_args}")

    generation_rows = []
    with gzip.open(output / "runtime-evidence.csv.gz", "rt", newline="") as handle:
        fields = ["case", "seed", "region", "mode", "status", "sample", "nanos", "allocated_bytes",
                  "heap_used_bytes", "gc_count", "gc_time_ms", "rss_bytes", "sample_start_epoch_ms",
                  "sample_end_epoch_ms", "jvm_uptime_start_ms", "jvm_uptime_end_ms", "thread_cpu_nanos",
                  "process_cpu_nanos", "jit_compilation_ms_delta", "benchmark_pid", "fingerprint",
                  "qualification_note"]
        for row in csv.DictReader(handle, fieldnames=fields):
            if row["mode"] in {"uncached", "shared-contracts"}:
                generation_rows.append(row)
    expected_count = len(selected_cases) * 2 * samples
    if len(generation_rows) != expected_count:
        raise RuntimeError(f"generation sample count {len(generation_rows)} != {expected_count}")
    counts = {}
    for row in generation_rows:
        key = (row["case"], row["mode"])
        counts[key] = counts.get(key, 0) + 1
    expected_keys = {(case, mode) for case in selected_cases for mode in ("uncached", "shared-contracts")}
    if set(counts) != expected_keys or any(count != samples for count in counts.values()):
        raise RuntimeError(f"unexpected case/mode sample counts: {counts}")

    expected_components = {
        "adaptive_refinement", "drainage_and_destinations", "lake_geometry_and_bathymetry",
        "lake_network_and_transfers", "physical_ports_and_connectors", "run_identity", "terrain_and_sources",
    }
    with (output / "field-hashes.csv").open(newline="") as handle:
        hash_rows = list(csv.DictReader(handle))
    expected_hash_keys = {(case, mode, str(sample)) for case in selected_cases
                          for mode in ("uncached", "shared-contracts") for sample in range(samples)}
    hash_groups: dict[tuple[str, str, str], list[dict[str, str]]] = {}
    for row in hash_rows:
        hash_groups.setdefault((row["case"], row["mode"], row["sample"]), []).append(row)
    if set(hash_groups) != expected_hash_keys or any(
        len(rows) != len(expected_components)
        or {row["component"] for row in rows} != expected_components
        or any(len(row["sha256"]) != 64 for row in rows)
        for rows in hash_groups.values()
    ):
        raise RuntimeError("field hash coverage is incomplete or does not match the seven-component schema")


def run_one(state: dict, report_dir: Path, run_id: str, role: str, revision_name: str,
            cases: str, case_names: list[str], order_slot: int | None = None, jfr: bool = False) -> None:
    worktree = Path(state["worktrees"][revision_name])
    is_x86 = revision_name == "C-x86"
    java_home = JAVA_21_X86_HOME if is_x86 else JAVA_23_HOME
    java_version = "21.0.6" if is_x86 else "23.0.2"
    java_arch = "x86_64" if is_x86 else "aarch64"
    env = make_env(java_home)
    revision = run(["git", "rev-parse", "HEAD"], cwd=worktree).stdout.strip()
    if revision != REVISIONS.get(revision_name, REVISIONS["C"]):
        raise RuntimeError(f"wrong worktree revision for {revision_name}: {revision}")
    class_files = {
        "regional_generator_class_sha256": worktree / "core/build/classes/kotlin/main/com/dungeonMaster/geography/RegionalTerrainGenerator.class",
        "routing_workspace_class_sha256": worktree / "core/build/classes/kotlin/main/com/dungeonMaster/geography/regionalstage/RegionalRoutingWorkspace.class",
    }
    expected_class_hashes = {
        key: sha256(path) if path.is_file() else "NOT_PRESENT" for key, path in class_files.items()
    }
    output = report_dir / "performance" / run_id
    if output.exists():
        manifest_path = output / "run-manifest.json"
        if not manifest_path.exists():
            raise RuntimeError(f"output already exists without a run manifest; refusing to overwrite: {output}")
        manifest = json.loads(manifest_path.read_text())
        status = manifest.get("status")
        if status in {"PASS", "PASS_RUNTIME_AND_SAMPLE_VALIDATION"}:
            if any(value == "NOT_PRESENT" for value in expected_class_hashes.values()):
                # The isolated worktree may have been recreated after a temporary
                # work-root cleanup. Rebuild only production classes so retained
                # benchmark evidence can still be checked against exact bytecode.
                compile_log = report_dir / "environment" / f"class-precompile-{revision_name}.log"
                compile_result = run(["./gradlew", ":core:classes", "--no-daemon", "--no-build-cache",
                                      "--console", "plain"], cwd=worktree, env=env,
                                     log_path=compile_log, check=False)
                if compile_result.returncode:
                    raise RuntimeError(f"class precompile failed for retained run {run_id}: "
                                       f"{compile_result.stdout[-4000:]}")
                expected_class_hashes = {
                    key: sha256(path) if path.is_file() else "NOT_PRESENT" for key, path in class_files.items()
                }
            check_output(output, case_names, samples_per_run(), java_version, java_arch, java_home, revision,
                         expected_class_hashes)
            if status != "PASS_RUNTIME_AND_SAMPLE_VALIDATION":
                manifest["status"] = "PASS_RUNTIME_AND_SAMPLE_VALIDATION"
                manifest["validated_utc"] = dt.datetime.now(dt.timezone.utc).isoformat()
                manifest_path.write_text(json.dumps(manifest, indent=2) + "\n")
            print(f"Validated retained completed run: {run_id}")
            return
        if status == "RUNNING":
            raise RuntimeError(f"output is still marked RUNNING; verify the process before resuming: {output}")
        if status not in {"FAILED", "INTERRUPTED_BY_USER_STOP"}:
            raise RuntimeError(f"output has unsupported terminal status {status!r}; refusing to overwrite: {output}")
        timestamp = dt.datetime.now(dt.timezone.utc).strftime("%Y%m%dT%H%M%SZ")
        archive = output.with_name(f"{run_id}-retained-{timestamp}")
        suffix = 1
        while archive.exists():
            archive = output.with_name(f"{run_id}-retained-{timestamp}-{suffix:02d}")
            suffix += 1
        shutil.move(str(output), str(archive))
        print(f"Retained incomplete prior attempt: {archive.name}")
    output.mkdir(parents=True)
    jfr_path = output / "diagnostic.jfr" if jfr else None
    capture_host(output / "host-before.txt")

    cleaned = worktree / ".phase3b4a41b2-cleaned"
    compiled = worktree / ".phase3b4a41b2-compiled"
    if not cleaned.exists():
        clean_cmd = ["./gradlew", "clean", "--no-daemon", "--console", "plain", "--info"]
        clean = run(clean_cmd, cwd=worktree, env=env, log_path=output / "gradle-clean.log")
        if clean.returncode:
            raise RuntimeError(f"Gradle clean failed for {revision_name}: {clean.stdout[-4000:]}")
        cleaned.write_text("clean\n")

    selection = cases
    args = [
        "./gradlew", ":core:terrainPhase3A4bRuntimeBenchmark",
        f"-PresearchArgs={output} {samples_per_run()}",
        "-Dterrain.research.export=FULL",
        "-Dterrain.research.fullBudgetBytes=10485760",
        "-Dterrain.research.selection=all",
        f"-Dterrain.benchmark.cases={selection}",
        f"-Dterrain.benchmark.warmups={WARMUP_COUNT}",
        "-Dterrain.benchmark.captureStages=false",
        "--no-daemon", "--no-build-cache", "--console", "plain",
    ]
    if jfr_path:
        args.append(f"-Dterrain.benchmark.jfr={jfr_path}")
    if not compiled.exists():
        args.append("--info")
    command_text = " ".join(args)
    (output / "reproduction-command.txt").write_text(command_text + "\n")
    manifest = {
        "run_id": run_id,
        "role": role,
        "revision_role": revision_name,
        "revision": revision,
        "cases_selection": cases,
        "case_names": case_names,
        "warmups_per_case_mode": WARMUP_COUNT,
        "samples_per_case_mode": samples_per_run(),
        "block_order_index": order_slot,
        "harness_sha256": state["harness_sha256"],
        "started_utc": dt.datetime.now(dt.timezone.utc).isoformat(),
        "command": args,
        "java_home_requested": str(java_home),
        "expected_java_version": java_version,
        "expected_arch": java_arch,
        "jfr_recording": str(jfr_path) if jfr_path else None,
        "status": "RUNNING",
    }
    (output / "run-manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    result = run(args, cwd=worktree, env=env, log_path=output / "gradle-benchmark.log", check=False)
    manifest["ended_utc"] = dt.datetime.now(dt.timezone.utc).isoformat()
    manifest["exit_code"] = result.returncode
    manifest["status"] = "PASS" if result.returncode == 0 else "FAILED"
    (output / "run-manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    capture_host(output / "host-after.txt")
    if result.returncode:
        raise RuntimeError(f"benchmark failed: {run_id}\n{result.stdout[-6000:]}")
    # A fresh worktree has no compiled classes when run_one starts. Resolve the
    # expected hashes after Gradle has produced the exact classes used by the JVM.
    expected_class_hashes = {
        key: sha256(path) if path.is_file() else "NOT_PRESENT" for key, path in class_files.items()
    }
    check_output(output, case_names, samples_per_run(), java_version, java_arch, java_home, revision,
                 expected_class_hashes)
    if jfr_path:
        if not jfr_path.is_file():
            raise RuntimeError(f"JFR recording was not produced: {jfr_path}")
        jfr_bin = str(java_home / "bin/jfr")
        run([jfr_bin, "summary", str(jfr_path)], log_path=output / "jfr-summary.txt")
        run([jfr_bin, "print", "--stack-depth", "5", "--events",
             "jdk.ExecutionSample,jdk.ObjectAllocationSample,jdk.GarbageCollection,jdk.GCPhasePause,"
             "jdk.SafepointBegin,jdk.SafepointEnd,jdk.Compilation,jdk.Deoptimization", str(jfr_path)],
            log_path=output / "jfr-selected-events.txt")
        if jfr_path.stat().st_size > 25 * 1024 * 1024:
            raise RuntimeError(f"JFR recording exceeds the per-artifact retention limit: {jfr_path.stat().st_size}")
    manifest["status"] = "PASS_RUNTIME_AND_SAMPLE_VALIDATION"
    (output / "run-manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    compiled.write_text("compiled\n")


def samples_per_run() -> int:
    return 10


def execute_phase(phase: str, state: dict, report_dir: Path) -> None:
    priority_names = ["qualified-lake-free", "adaptive-routing", "known-unsatisfied"]
    full_names = ["qualified-lake-free", "spatial-transit", "adaptive-routing",
                  "lake-bearing-scoped-balance", "known-unsatisfied"]
    if phase == "repeatability":
        for index in range(1, 4):
            run_one(state, report_dir, f"native-C-repeat-pipeline3-{index:02d}", "native C repeatability, pipeline 3, schema 2, 10 warmups",
                    "C", PRIORITY_CASES, priority_names)
    elif phase == "priority":
        for block_index, (schedule, revisions) in enumerate(PERMUTATIONS, start=1):
            for slot, revision in enumerate(revisions, start=1):
                run_one(state, report_dir, f"priority-block-{block_index:02d}-{revision}",
                        "matched priority comparison", revision, PRIORITY_CASES, priority_names, slot)
    elif phase == "full":
        for block_index, (schedule, revisions) in enumerate(PERMUTATIONS[3:], start=4):
            for slot, revision in enumerate(revisions, start=1):
                run_one(state, report_dir, f"full-block-{block_index:02d}-{revision}",
                        "matched full corpus confirmation", revision, ALL_CASES, full_names, slot)
    elif phase == "translated":
        run_one(state, report_dir, "translated-C-JDK21-x86-diagnostic", "same-C translated-runtime diagnostic",
                "C-x86", PRIORITY_CASES, priority_names)
    elif phase == "diagnostic":
        run_one(state, report_dir, "native-C-jfr-pipeline3-01", "targeted JFR runtime diagnostic, pipeline 3",
                "C", PRIORITY_CASES, priority_names, jfr=True)
    else:
        raise ValueError(f"unknown phase: {phase}")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--phase", required=True, choices=["repeatability", "priority", "full", "translated", "diagnostic"])
    parser.add_argument("--work-root", type=Path, required=True)
    args = parser.parse_args()
    script = Path(__file__).resolve()
    repo = script.parents[4]
    report_dir = script.parents[1]
    harness = report_dir / "benchmark" / HARNESS_NAME
    state = prepare(args.work_root.resolve(), repo, harness)
    execute_phase(args.phase, state, report_dir)
    print(f"Completed {args.phase}; evidence: {report_dir / 'performance'}")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:  # retain partial output and make the failed condition visible
        print(f"qualification runner failed: {exc}", file=sys.stderr)
        raise
