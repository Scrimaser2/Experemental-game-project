#!/usr/bin/env python3
"""Admission and integrity checks for the 6.1 line-L local benchmark series.

Validates the frozen measurement plan against the raw evidence of every fork
before any aggregate is computed. It deliberately re-reads primary files; a
Gradle/process exit code is never used as proof for an individual sample.

Exit codes: 0 = VALID, 2 = INVALID, 3 = INCOMPLETE (fewer than three forks).
"""

from __future__ import annotations

import argparse
import csv
import gzip
import hashlib
import json
from pathlib import Path

MODES = ("uncached", "shared-contracts")
COMPONENTS = {
    "adaptive_refinement", "drainage_and_destinations", "lake_geometry_and_bathymetry",
    "lake_network_and_transfers", "physical_ports_and_connectors", "run_identity", "terrain_and_sources",
}
SAMPLE_COLUMNS = [
    "case", "seed", "region", "mode", "status", "sample", "nanos", "allocated_bytes",
    "heap_used_bytes", "gc_count", "gc_time_ms", "rss_bytes", "sample_start_epoch_ms",
    "sample_end_epoch_ms", "jvm_uptime_start_ms", "jvm_uptime_end_ms", "thread_cpu_nanos",
    "process_cpu_nanos", "jit_compilation_ms_delta", "benchmark_pid", "fingerprint",
    "qualification_note",
]


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def read_properties(path: Path) -> dict[str, str]:
    return dict(line.split("=", 1) for line in path.read_text().splitlines() if "=" in line)


def read_samples(path: Path) -> list[dict[str, str]]:
    rows = []
    with gzip.open(path, "rt", encoding="utf-8", newline="") as stream:
        for fields in csv.reader(stream):
            if not fields:
                continue
            if len(fields) < 22:
                raise ValueError(f"short runtime-evidence row ({len(fields)} fields)")
            row = dict(zip(SAMPLE_COLUMNS[:20], fields[:20]))
            row["fingerprint"] = ",".join(fields[20:-1])
            row["qualification_note"] = fields[-1]
            rows.append(row)
    return rows


def read_field_hashes(path: Path) -> dict[tuple, str]:
    hashes = {}
    with path.open(newline="") as stream:
        reader = csv.DictReader(stream)
        for row in reader:
            key = (row["case"], row["seed"], row["region"], row["mode"], int(row["sample"]), row["component"])
            if key in hashes:
                raise ValueError(f"duplicate field-hash identity {key}")
            if row["component"] not in COMPONENTS:
                raise ValueError(f"unknown field component {row['component']}")
            if len(row["sha256"]) != 64:
                raise ValueError(f"invalid field digest for {key}")
            hashes[key] = row["sha256"]
    return hashes


def validate_fork(plan: dict, fork_dir: Path) -> tuple[list[str], dict]:
    errors: list[str] = []
    facts: dict = {"fork": fork_dir.name}
    meta = read_properties(fork_dir / "run-meta.txt")
    source = plan["source"]
    for key, expected in (("revision", source["revision"]), ("tree", source["tree"]),
                          ("harness_sha256", source["harness_sha256_v2"]),
                          ("plan_sha256", plan["frozen_sha256"])):
        if meta.get(key) != expected:
            errors.append(f"{fork_dir.name}: run-meta {key} {meta.get(key)!r} != plan {expected!r}")
    evidence = fork_dir / "evidence"
    runtime = read_properties(evidence / "runtime-environment.properties")
    workload = plan["workload"]
    jvm = plan["jvm"]
    for key, expected in (
        ("benchmark_revision", source["revision"]),
        ("harness_sha256", source["harness_sha256_v2"]),
        ("benchmark_warmups", str(workload["warmups_per_case_mode"])),
        ("benchmark_stabilization_millis", str(workload["stabilization_millis_per_case_mode"])),
        ("benchmark_provider_observation", "false"),
        ("benchmark_isolated", "false"),
        ("java.version", jvm["version"]),
        ("os.arch", "aarch64"),
        ("available_processors", "6"),
        ("max_heap_bytes", str(jvm["max_heap_bytes"])),
    ):
        if runtime.get(key) != expected:
            errors.append(f"{fork_dir.name}: runtime {key} {runtime.get(key)!r} != {expected!r}")
    for option in jvm["options"] + [f"-Dterrain.research.export=FULL",
                                   f"-Dterrain.research.fullBudgetBytes={workload['research_export']['budget_bytes']}"]:
        if option not in runtime.get("jvm_input_arguments", ""):
            errors.append(f"{fork_dir.name}: JVM option missing: {option}")
    try:
        samples = read_samples(evidence / "runtime-evidence.csv.gz")
    except (OSError, ValueError, EOFError, gzip.BadGzipFile) as error:
        return errors + [f"{fork_dir.name}: unreadable runtime evidence: {error}"], facts
    expected_pairs = {(case["scenario"], mode): case for case in workload["cases"] for mode in MODES}
    counts: dict[tuple[str, str], int] = {}
    indices: dict[tuple[str, str], set[int]] = {}
    statuses: dict[tuple[str, str], set[str]] = {}
    fingerprints: dict[tuple[str, str], set[str]] = {}
    pids = set()
    starts = set()
    for row in samples:
        key = (row["case"], row["mode"])
        if key not in expected_pairs:
            errors.append(f"{fork_dir.name}: unexpected sample pair {key}")
            continue
        case = expected_pairs[key]
        counts[key] = counts.get(key, 0) + 1
        indices.setdefault(key, set()).add(int(row["sample"]))
        statuses.setdefault(key, set()).add(row["status"])
        fingerprints.setdefault(key, set()).add(row["fingerprint"])
        pids.add(row["benchmark_pid"])
        starts.add(row["jvm_uptime_start_ms"])
        if row["seed"] != str(case["seed"]):
            errors.append(f"{fork_dir.name}: {key} seed {row['seed']} != plan {case['seed']}")
        if key[0] == "known-unsatisfied" and row["status"] != "UNSATISFIED_CONSTRAINTS":
            errors.append(f"{fork_dir.name}: RG05 status changed to {row['status']}")
        if key[0] != "known-unsatisfied" and row["status"] != "PASS":
            errors.append(f"{fork_dir.name}: {key} status {row['status']}")
        for field in ("nanos", "thread_cpu_nanos", "allocated_bytes"):
            if int(row[field]) < 0:
                errors.append(f"{fork_dir.name}: {key} negative {field}")
        if not row["fingerprint"]:
            errors.append(f"{fork_dir.name}: {key} missing fingerprint")
    for key in expected_pairs:
        if counts.get(key) != workload["measured_samples_per_case_mode"]:
            errors.append(f"{fork_dir.name}: {key} has {counts.get(key)} samples, expected {workload['measured_samples_per_case_mode']}")
        if indices.get(key) != set(range(workload["measured_samples_per_case_mode"])):
            errors.append(f"{fork_dir.name}: {key} sample indices are not 0..9 without duplicates: {sorted(indices.get(key, []))}")
    if len(pids) != 1:
        errors.append(f"{fork_dir.name}: expected one benchmark PID, observed {sorted(pids)}")
    facts.update({"pid": sorted(pids), "pairs": {f"{k[0]}|{k[1]}": {
        "count": counts.get(k, 0), "statuses": sorted(statuses.get(k, set())),
        "fingerprints": len(fingerprints.get(k, set()))} for k in expected_pairs}})
    hashes = read_field_hashes(evidence / "field-hashes.csv")
    facts["field_hash_count"] = len(hashes)
    expected_hash_keys = {(row["case"], row["seed"], row["region"], row["mode"], int(row["sample"]))
                          for row in samples}
    if {key[:5] for key in hashes} != expected_hash_keys:
        errors.append(f"{fork_dir.name}: field-hash coverage differs from runtime samples")
    if len(hashes) != len(expected_hash_keys) * len(COMPONENTS):
        errors.append(f"{fork_dir.name}: field-hash count {len(hashes)} != {len(expected_hash_keys) * len(COMPONENTS)}")
    try:
        export = json.loads((evidence / "research-export-summary.json").read_text())
    except (OSError, json.JSONDecodeError) as error:
        errors.append(f"{fork_dir.name}: export summary unreadable: {error}")
        export = {}
    expected_rows = len(expected_pairs) * workload["measured_samples_per_case_mode"]
    if export.get("mode") != "FULL" or export.get("exportComplete") is not True:
        errors.append(f"{fork_dir.name}: export is not complete FULL output")
    if export.get("recordsTruncated") != 0:
        errors.append(f"{fork_dir.name}: export truncated")
    if export.get("measurementsEvaluated") != expected_rows or export.get("recordsPersisted") != expected_rows:
        errors.append(f"{fork_dir.name}: export rows {export.get('measurementsEvaluated')}/{export.get('recordsPersisted')} != {expected_rows}")
    if not isinstance(export.get("bytesWritten"), int) or export["bytesWritten"] > workload["research_export"]["budget_bytes"]:
        errors.append(f"{fork_dir.name}: export bytes exceed budget")
    with (evidence / "protocol-stages.csv").open(newline="") as stream:
        protocol = list(csv.DictReader(stream))
    stages = [row["stage"] for row in protocol]
    if stages.count("jvm-initialization") != 1:
        errors.append(f"{fork_dir.name}: JVM initialization record missing or duplicated")
    for key in expected_pairs:
        selected = [row for row in protocol if row["case"] == key[0] and row["mode"] == key[1]]
        for stage in ("numerical-warmup", "fingerprint-warmup"):
            warmup_indices = sorted(int(row["index"]) for row in selected if row["stage"] == stage)
            if warmup_indices != list(range(workload["warmups_per_case_mode"])):
                errors.append(f"{fork_dir.name}: {key} {stage} indices {warmup_indices}")
        if len([row for row in selected if row["stage"] == "measurement-stabilization"]) != 1:
            errors.append(f"{fork_dir.name}: {key} stabilization record missing")
    with (evidence / "regional-generation-invocations.csv").open(newline="") as stream:
        invocations = {(row["case"], row["mode"]): int(row["regional_generator_invocations"])
                       for row in csv.DictReader(stream)}
    expected_invocations = workload["warmups_per_case_mode"] + workload["measured_samples_per_case_mode"]
    if invocations != {key: expected_invocations for key in expected_pairs}:
        errors.append(f"{fork_dir.name}: generation invocations differ from protocol: {invocations}")
    facts["export"] = export
    facts["protocol_rows"] = len(protocol)
    return errors, facts


def validate_series(plan: dict, fork_dirs: list[Path],
                    historical_hashes: dict[tuple, str] | None = None) -> dict:
    result: dict = {"status": "VALID", "forks": [], "errors": []}
    if len(fork_dirs) < 3:
        result["status"] = "INCOMPLETE"
        result["errors"].append(f"{len(fork_dirs)} forks supplied; three independent JVM processes are required")
    all_errors = []
    facts = []
    for fork_dir in fork_dirs:
        errors, fact = validate_fork(plan, fork_dir)
        all_errors.extend(errors)
        facts.append(fact)
    pids = [pid for fact in facts for pid in fact.get("pid", [])]
    if len(pids) != len(set(pids)):
        all_errors.append(f"benchmark PIDs are not independent across forks: {pids}")
    fingerprints: dict[tuple[str, str], set[str]] = {}
    for fork_dir in fork_dirs:
        try:
            for row in read_samples(fork_dir / "evidence/runtime-evidence.csv.gz"):
                fingerprints.setdefault((row["case"], row["mode"]), set()).add(row["fingerprint"])
        except (OSError, ValueError, EOFError, gzip.BadGzipFile):
            pass
    for key, values in sorted(fingerprints.items()):
        if len(values) != 1:
            all_errors.append(f"cross-fork fingerprint mismatch for {key}: {len(values)} distinct values")
    if historical_hashes is not None:
        compared = mismatched = 0
        for fork_dir in fork_dirs:
            try:
                hashes = read_field_hashes(fork_dir / "evidence/field-hashes.csv")
            except (OSError, ValueError):
                continue
            for key, digest in hashes.items():
                pin = historical_hashes.get((key[0], key[3], key[5]))
                if pin is None:
                    continue
                compared += 1
                if digest != pin:
                    mismatched += 1
                    all_errors.append(f"historical numerical pin mismatch {key}: {digest} != {pin}")
        result["historical_pins_compared"] = compared
        result["historical_pins_mismatched"] = mismatched
    result["errors"] = all_errors
    if all_errors and result["status"] == "VALID":
        result["status"] = "INVALID"
    result["forks"] = facts
    return result


def load_historical_hashes(path: Path) -> dict[tuple, str]:
    pins = {}
    with path.open(newline="") as stream:
        for row in csv.DictReader(stream):
            pins[(row["case"], row["mode"], row["component"])] = row["sha256"]
    return pins


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--plan", type=Path, required=True)
    parser.add_argument("--runs-root", type=Path, required=True)
    parser.add_argument("--forks", nargs="+", default=["fork1", "fork2", "fork3"])
    parser.add_argument("--historical-field-hashes", type=Path)
    parser.add_argument("--json-out", type=Path)
    parser.add_argument("--frozen-sha256", help="expected SHA-256 of the plan file")
    args = parser.parse_args()
    plan = json.loads(args.plan.read_text())
    plan_sha = sha256_file(args.plan)
    plan["frozen_sha256"] = plan_sha
    if args.frozen_sha256 and args.frozen_sha256 != plan_sha:
        print(f"plan digest {plan_sha} != frozen {args.frozen_sha256}")
        return 2
    pins = load_historical_hashes(args.historical_field_hashes) if args.historical_field_hashes else None
    result = validate_series(plan, [args.runs_root / fork for fork in args.forks], pins)
    result["plan_sha256"] = plan_sha
    text = json.dumps(result, indent=2, sort_keys=True)
    if args.json_out:
        args.json_out.parent.mkdir(parents=True, exist_ok=True)
        args.json_out.write_text(text + "\n")
    print(text)
    return 0 if result["status"] == "VALID" else (3 if result["status"] == "INCOMPLETE" else 2)


if __name__ == "__main__":
    raise SystemExit(main())
