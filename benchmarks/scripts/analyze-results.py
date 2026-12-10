#!/usr/bin/env python3
"""Rebuild local repeatability, comparison, and integrity reports from VPS archives."""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import math
import os
from pathlib import Path
import shutil
import statistics
import subprocess
import sys

from benchmark_protocol import (
    CASE_NAMES,
    FIELD_COMPONENTS,
    MODES,
    REVISIONS,
    REVISION_ORDERS,
    ValidationError,
    bootstrap_interval,
    classify_preflight,
    classify_run,
    parse_runtime_samples,
    parse_field_hashes,
    process_medians,
    repeatability_gate,
    sha256_file,
    telemetry_missing_keys,
    validate_payload_checksums,
    validate_manifest,
)


def read_properties(path: Path) -> dict[str, str]:
    values = {}
    for line in path.read_text().splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            values[key] = value
    return values


def expected_arch(platform: str) -> set[str]:
    # JVM vendors use both GNU/Linux kernel names and Java VM architecture names.
    return {"linux/amd64": {"x86_64", "amd64"}, "linux/arm64": {"aarch64", "arm64"}}[platform]


def validate_protocol_evidence(run_dir: Path, manifest: dict, cases: set[str], sample_count: int):
    errors = []
    protocol_rows = []
    invocation_rows = []
    warmups = manifest.get("protocol", {}).get("warmups")
    if not isinstance(warmups, int) or not 0 <= warmups <= 200:
        return protocol_rows, invocation_rows, ["run has an invalid bounded warm-up count"]
    stage_path = run_dir / "protocol-stages.csv"
    try:
        with stage_path.open(newline="") as stream:
            reader = csv.DictReader(stream)
            required = {"case", "seed", "mode", "stage", "index", "wall_nanos", "thread_cpu_nanos",
                        "process_cpu_nanos", "allocated_bytes", "jit_compilation_ms_delta", "rss_bytes", "fingerprint"}
            if not reader.fieldnames or not required.issubset(reader.fieldnames):
                raise ValidationError("protocol-stage CSV is missing required columns")
            protocol_rows = list(reader)
        stages = [row.get("stage") for row in protocol_rows]
        if stages.count("jvm-initialization") != 1:
            errors.append("protocol evidence must contain one JVM initialization record")
        for case in cases:
            for mode in MODES:
                selected = [row for row in protocol_rows if row.get("case") == case and row.get("mode") == mode]
                for stage in ("numerical-warmup", "fingerprint-warmup"):
                    rows = [row for row in selected if row.get("stage") == stage]
                    if len(rows) != warmups or sorted(int(row["index"]) for row in rows) != list(range(warmups)):
                        errors.append(f"{case}/{mode} has incomplete {stage} evidence")
                    for row in rows:
                        for key in ("wall_nanos", "thread_cpu_nanos", "process_cpu_nanos", "allocated_bytes",
                                    "jit_compilation_ms_delta", "rss_bytes"):
                            value = int(row[key])
                            if value < -1:
                                errors.append(f"{case}/{mode} has invalid {key} in {stage}")
                stabilization = [row for row in selected if row.get("stage") == "measurement-stabilization"]
                if len(stabilization) != 1 or stabilization[0].get("index") != "0":
                    errors.append(f"{case}/{mode} has incomplete stabilization evidence")
    except (OSError, KeyError, TypeError, ValueError, csv.Error, ValidationError) as error:
        errors.append(f"protocol-stage evidence is invalid: {error}")

    invocation_path = run_dir / "regional-generation-invocations.csv"
    try:
        with invocation_path.open(newline="") as stream:
            reader = csv.DictReader(stream)
            if not reader.fieldnames or not {"case", "mode", "regional_generator_invocations"}.issubset(reader.fieldnames):
                raise ValidationError("generation-invocation CSV is missing required columns")
            invocation_rows = list(reader)
        counts = {}
        for row in invocation_rows:
            key = (row["case"], row["mode"])
            if key in counts:
                errors.append(f"duplicate generation-invocation identity: {key}")
            counts[key] = int(row["regional_generator_invocations"])
        expected = {(case, mode): warmups + sample_count for case in cases for mode in MODES}
        if counts != expected:
            errors.append(f"regional-generation invocation counts differ from protocol: {counts}")
    except (OSError, KeyError, TypeError, ValueError, csv.Error, ValidationError) as error:
        errors.append(f"generation-invocation evidence is invalid: {error}")
    return protocol_rows, invocation_rows, errors


def validate_run(run_dir: Path, manifest: dict, platform: str, release_id: str,
                 release_dir: Path | None):
    errors = []
    if manifest.get("execution_mode") != "direct-jvm":
        errors.append("run did not use the declared direct-JVM execution mode")
    role = manifest.get("revision_role")
    if role not in REVISIONS or manifest.get("revision") != REVISIONS.get(role):
        errors.append("source revision identity does not match the predeclared A/B/C role")
    if manifest.get("release_id") != release_id:
        errors.append("run references a different immutable release")
    if manifest.get("platform") != platform:
        errors.append("run platform differs from the selected target")
    runtime_path = run_dir / "runtime-environment.properties"
    sample_path = run_dir / "runtime-evidence.csv.gz"
    required = (runtime_path, sample_path, run_dir / "field-hashes.csv", run_dir / "linux-telemetry.csv",
                run_dir / "protocol-stages.csv", run_dir / "regional-generation-invocations.csv",
                run_dir / "research-export-summary.json")
    if manifest.get("protocol", {}).get("jfr") is True:
        required += (run_dir / "diagnostic.jfr",)
    missing = [path.name for path in required if not path.is_file()]
    errors.extend(classify_run(manifest.get("status"), manifest.get("exit_code"), missing))
    if errors and not runtime_path.is_file():
        return [], {}, [], [], errors
    runtime = read_properties(runtime_path) if runtime_path.is_file() else {}
    expected = {
        "measurement_schema": "3",
        "benchmark_revision": REVISIONS.get(role, ""),
        "harness_sha256": manifest.get("harness_sha256", ""),
        "java.version": "23.0.2",
        "available_processors": "6",
        "max_heap_bytes": str(2 * 1024**3),
        "benchmark_provider_observation": "false",
        "benchmark_isolated": str(manifest.get("protocol", {}).get("isolated", False)).lower(),
        "benchmark_warmups": str(manifest.get("protocol", {}).get("warmups", "")),
        "benchmark_stabilization_millis": str(manifest.get("protocol", {}).get("stabilization_millis", "")),
    }
    for key, value in expected.items():
        if value and runtime.get(key) != value:
            errors.append(f"runtime identity mismatch {key}: {runtime.get(key)!r} != {value!r}")
    if runtime.get("os.arch") not in expected_arch(platform):
        errors.append(f"runtime identity mismatch os.arch: {runtime.get('os.arch')!r} is not valid for {platform}")
    jvm_args = runtime.get("jvm_input_arguments", "")
    for arg in ("-Xms512m", "-Xmx2g", "-XX:+UseG1GC", "-XX:ActiveProcessorCount=6",
                "-Dterrain.research.export=FULL", "-Dterrain.research.fullBudgetBytes=67108864"):
        if arg not in jvm_args:
            errors.append(f"required JVM option missing: {arg}")
    if release_dir and role in REVISIONS:
        try:
            identity = json.loads((release_dir / "revisions" / role / "revision.json").read_text())
            for runtime_key, identity_key in (("regional_generator_class_sha256", "com.dungeonMaster.geography.RegionalTerrainGenerator"),
                                              ("routing_workspace_class_sha256", "com.dungeonMaster.geography.regionalstage.RegionalRoutingWorkspace")):
                if identity["class_sha256"].get(identity_key) == "NOT_PRESENT":
                    if runtime.get(runtime_key) != "NOT_PRESENT":
                        errors.append(f"unexpected production class presence: {runtime_key}")
                    continue
                if runtime.get(runtime_key) != identity["class_sha256"].get(identity_key):
                    errors.append(f"loaded production class hash mismatch: {runtime_key}")
            if identity.get("harness_sha256") != runtime.get("harness_sha256"):
                errors.append("loaded harness hash differs from the release identity")
        except (OSError, KeyError, json.JSONDecodeError) as error:
            errors.append(f"release class identity is unavailable: {error}")
    rows = []
    if sample_path.is_file():
        try:
            rows = parse_runtime_samples(sample_path)
        except (OSError, ValidationError) as error:
            errors.append(f"sample validation failed: {error}")
    requested = manifest.get("protocol", {}).get("cases", "")
    expected_cases = set(CASE_NAMES) if requested == "all" else set(requested.split(","))
    counts = {(case, mode): 0 for case in expected_cases for mode in MODES}
    for row in rows:
        key = (row["case"], row["mode"])
        if key not in counts:
            errors.append(f"unexpected generation sample case/mode: {key}")
        else:
            counts[key] += 1
    sample_count = manifest.get("protocol", {}).get("samples_per_case_mode")
    if not isinstance(sample_count, int) or any(value != sample_count for value in counts.values()):
        errors.append(f"sample count coverage does not match protocol: {counts}")
    expected_export_rows = len(expected_cases) * len(MODES) * sample_count if isinstance(sample_count, int) else -1
    run_export = manifest.get("research_export", {})
    if (run_export.get("mode") != "FULL" or run_export.get("budget_bytes") != 67_108_864
            or run_export.get("requested_rows") != expected_export_rows):
        errors.append("run manifest full-evidence export policy differs from requested case/mode coverage")
    export_path = run_dir / "research-export-summary.json"
    if export_path.is_file():
        try:
            export_summary = json.loads(export_path.read_text())
            release_manifest = json.loads((release_dir / "manifest.json").read_text()) if release_dir else {}
            export_budget = release_manifest.get("runtime", {}).get("research_export_budget_bytes")
            requested_rows = expected_export_rows
            if export_summary.get("mode") != "FULL" or export_summary.get("exportComplete") is not True:
                errors.append("research export did not complete in FULL mode")
            if export_summary.get("recordsTruncated") != 0:
                errors.append("research export truncated one or more requested samples")
            if (export_summary.get("measurementsEvaluated") != requested_rows
                    or export_summary.get("recordsPersisted") != requested_rows):
                errors.append("full research export persisted row count differs from requested timed measurements")
            if (not isinstance(export_budget, int) or export_budget != 67_108_864
                    or not isinstance(export_summary.get("bytesWritten"), int)
                    or export_summary["bytesWritten"] > export_budget):
                errors.append("research export byte count exceeds or does not declare the frozen 64 MiB budget")
        except (OSError, TypeError, ValueError, json.JSONDecodeError) as error:
            errors.append(f"research export summary is invalid: {error}")
    protocol_rows, invocation_rows, evidence_errors = validate_protocol_evidence(
        run_dir, manifest, expected_cases, sample_count if isinstance(sample_count, int) else -1)
    errors.extend(evidence_errors)
    field_hashes = {}
    field_hash_path = run_dir / "field-hashes.csv"
    if field_hash_path.is_file():
        try:
            field_hashes = parse_field_hashes(field_hash_path)
            sample_keys = {(row["case"], row["seed"], row["region"], row["mode"], int(row["sample"])) for row in rows}
            hashed_keys = {key[:5] for key in field_hashes}
            if sample_keys != hashed_keys:
                errors.append("field-hash coverage does not exactly match runtime samples")
        except (OSError, ValueError, ValidationError) as error:
            errors.append(f"field-hash validation failed: {error}")
    component_sets = {}
    for key in field_hashes:
        component_sets.setdefault(key[:5], set()).add(key[5])
    if component_sets and any(value != FIELD_COMPONENTS for value in component_sets.values()):
        errors.append("field-hash components differ from the seven preserved canonical fields")
    manifest["validated_protocol_stages"] = protocol_rows
    manifest["validated_generation_invocations"] = invocation_rows
    telemetry = run_dir / "linux-telemetry.csv"
    if telemetry.is_file():
        try:
            with telemetry.open(newline="") as stream:
                telemetry_rows = list(csv.DictReader(stream))
            missing_telemetry = telemetry_missing_keys(telemetry_rows)
            manifest["telemetry_missing_fields"] = missing_telemetry
        except (OSError, csv.Error) as error:
            errors.append(f"telemetry parse failed: {error}")
    return rows, field_hashes, protocol_rows, invocation_rows, errors


def save_reports(output: Path, report: dict, markdown: str) -> None:
    output.mkdir(parents=True, exist_ok=True)
    (output / "analysis.json").write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
    (output / "acceptance-report.md").write_text(markdown)


def approve_host(args: argparse.Namespace) -> int:
    if args.host_decision not in {"PASS", "BLOCKED"}:
        raise ValidationError("host decision must be the explicit manual choice PASS or BLOCKED")
    report = args.approve_host_report.resolve(strict=True)
    content = report.read_text(errors="replace")
    if "phase=phase3b4a41b3-host-preflight" not in content:
        raise ValidationError("selected file is not a phase 3B.4a.4.1b.3 host preflight report")
    args.approval_output.parent.mkdir(parents=True, exist_ok=True)
    args.approval_output.write_text(
        f"host_qualification={args.host_decision}\nplatform={args.platform}\n"
        f"release_id={args.release_id}\nhost_report_sha256={sha256_file(report)}\n"
    )
    print(f"Host approval marker written to {args.approval_output}; transfer it using SFTP.")
    return 0


def approve_repeatability_adjustment(args: argparse.Namespace) -> int:
    analysis_path = args.approve_repeatability_adjustment.resolve(strict=True)
    note_path = args.adjustment_note.resolve(strict=True)
    if not note_path.is_file() or not 1 <= note_path.stat().st_size <= 8192:
        raise ValidationError("adjustment note must be a non-empty local text file of at most 8 KiB")
    analysis = json.loads(analysis_path.read_text())
    budget = analysis.get("experiment_budget", {})
    if (analysis.get("release_id") != args.release_id or analysis.get("platform") != args.platform
            or analysis.get("host_qualification") != "PASS" or analysis.get("repeatability") != "FAIL"
            or analysis.get("repeatability_round") != 1 or analysis.get("repeatability_round_successes") != 3
            or budget.get("repeatability_successes") != 3):
        raise ValidationError("round 2 requires a failed, complete round 1 analysis for this qualified host and release")
    if args.release_dir is None:
        raise ValidationError("the release directory is required to approve a common harness")
    release_dir = args.release_dir.resolve(strict=True)
    revision = json.loads((release_dir / "revisions/C/revision.json").read_text())
    if revision.get("harness_sha256") != analysis.get("harness_sha256"):
        raise ValidationError("round 1 analysis uses a different common harness")
    round_one = [run for run in analysis.get("runs", [])
                 if run.get("phase") == "repeatability" and run.get("run_id", "").startswith("preflight-C-r1-")]
    baseline_warmups = {run.get("warmups") for run in round_one}
    baseline_stabilization = {run.get("stabilization_millis") for run in round_one}
    if len(round_one) != 3 or len(baseline_warmups) != 1 or len(baseline_stabilization) != 1:
        raise ValidationError("round 1 run manifests do not share one complete warm-up/stabilization policy")
    if (args.adjusted_warmups is None or not 1 <= args.adjusted_warmups <= 200
            or args.adjusted_warmups == next(iter(baseline_warmups))):
        raise ValidationError("the single approved adjustment must select a different bounded warm-up count")
    if (args.adjusted_stabilization_millis is None or not 0 <= args.adjusted_stabilization_millis <= 60_000
            or args.adjusted_stabilization_millis != next(iter(baseline_stabilization))):
        raise ValidationError("this adjustment changes warm-ups only; stabilization must remain at its round-1 value")
    args.approval_output.parent.mkdir(parents=True, exist_ok=True)
    args.approval_output.write_text(
        "repeatability_adjustment=APPROVED\n"
        f"release_id={args.release_id}\nplatform={args.platform}\n"
        f"harness_sha256={revision['harness_sha256']}\n"
        f"warmups={args.adjusted_warmups}\nstabilization_millis={args.adjusted_stabilization_millis}\n"
        f"analysis_sha256={sha256_file(analysis_path)}\n"
        f"note_sha256={sha256_file(note_path)}\n"
    )
    print(f"Single repeatability adjustment approval written to {args.approval_output}; transfer it and the note using SFTP.")
    return 0


def performance_verdict(host_qualification: str, repeatability: str, comparison: str,
                        strong_regression: bool) -> str:
    if host_qualification != "PASS":
        return "PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_HOST"
    if repeatability == "FAIL":
        return "PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY"
    if comparison == "PASS":
        return "PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_QUALIFIED"
    if comparison == "FAIL_GATES" and strong_regression:
        return "PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_REGRESSION_CONFIRMED"
    return "PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE"


def analyze(args: argparse.Namespace) -> int:
    result_root = args.results_dir.resolve(strict=True)
    if not args.release_dir:
        raise ValidationError("--release-dir is required to verify packaged class and payload identities")
    release_dir = args.release_dir.resolve(strict=True)
    if args.platform not in {"linux/amd64", "linux/arm64"}:
        raise ValidationError("provide --platform linux/amd64 or linux/arm64")
    validate_payload_checksums(result_root, require_complete=True)
    try:
        manifest_hash, _ = (release_dir / "manifest.sha256").read_text().split(maxsplit=1)
        if sha256_file(release_dir / "manifest.json") != manifest_hash:
            raise ValidationError("release manifest checksum mismatch")
        release_manifest = json.loads((release_dir / "manifest.json").read_text())
        if release_manifest.get("release_id") != args.release_id:
            raise ValidationError("local release identity does not match requested release id")
        validate_manifest(release_dir, release_manifest, args.platform)
        validate_payload_checksums(release_dir, require_complete=True)
    except (OSError, ValueError, json.JSONDecodeError) as error:
        raise ValidationError(f"local release validation failed: {error}") from error
    manifests = sorted(result_root.rglob("run-manifest.json"))
    report = {
        "release_id": args.release_id,
        "platform": args.platform,
        "harness_sha256": release_manifest.get("harness_sha256"),
        "historical_verdict": "PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE",
        "host_qualification": "UNAVAILABLE",
        "repeatability": "NOT_RUN",
        "comparison": "NOT_RUN",
        "performance_verdict": "PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE",
        "runs": [],
        "gate_rows": [],
        "invalid_attempts": [],
        "fingerprints": "NOT_CHECKED",
        "telemetry_notes": [],
        "allocation_profiles": [],
        "generation_invocations": [],
        "jit_warmup_profiles": [],
        "jfr_diagnostics": [],
    }
    all_samples: dict[Path, list[dict[str, str]]] = {}
    field_hashes_by_run: dict[Path, dict[tuple[str, str, str, str, int, str], str]] = {}
    protocol_evidence_by_run: dict[Path, list[dict[str, str]]] = {}
    invocation_evidence_by_run: dict[Path, list[dict[str, str]]] = {}
    process_info: dict[Path, dict] = {}
    for manifest_path in manifests:
        run_dir = manifest_path.parent
        try:
            manifest = json.loads(manifest_path.read_text())
        except json.JSONDecodeError as error:
            report["invalid_attempts"].append({"run": str(run_dir), "reasons": [f"invalid JSON manifest: {error}"]})
            continue
        rows, hashes, protocol_rows, invocation_rows, errors = validate_run(
            run_dir, manifest, args.platform, args.release_id, release_dir)
        process_info[run_dir] = manifest
        if errors:
            report["invalid_attempts"].append({"run_id": manifest.get("run_id", run_dir.name), "reasons": errors})
        else:
            all_samples[run_dir] = rows
            field_hashes_by_run[run_dir] = hashes
            protocol_evidence_by_run[run_dir] = protocol_rows
            invocation_evidence_by_run[run_dir] = invocation_rows
        missing_fields = manifest.get("telemetry_missing_fields", [])
        if missing_fields:
            report["telemetry_notes"].append({"run_id": manifest.get("run_id"),
                                               "missing_fields": missing_fields,
                                               "interpretation": "unavailable telemetry is not a measured zero"})
        report["runs"].append({"run_id": manifest.get("run_id"), "phase": manifest.get("phase"),
                               "role": manifest.get("revision_role"), "status": manifest.get("status"),
                               "valid": not errors, "warmups": manifest.get("protocol", {}).get("warmups"),
                               "stabilization_millis": manifest.get("protocol", {}).get("stabilization_millis"),
                               "reasons": errors})

    for run_dir, rows in all_samples.items():
        grouped_allocations: dict[tuple[str, str], list[int]] = {}
        for row in rows:
            grouped_allocations.setdefault((row["case"], row["mode"]), []).append(int(row["allocated_bytes"]))
        for (case, mode), values in sorted(grouped_allocations.items()):
            median = statistics.median(values)
            profile = {"run_id": process_info[run_dir].get("run_id"), "revision_role": process_info[run_dir].get("revision_role"),
                       "case": case, "mode": mode, "sample_count": len(values), "median_bytes": median,
                       "min_bytes": min(values), "max_bytes": max(values),
                       "within_process_relative_spread": max(values) / min(values) - 1 if min(values) else None}
            if case == "adaptive-routing" and mode == "uncached":
                profile["approximate_mib_bucket"] = round(median / (1024 * 1024))
            report["allocation_profiles"].append(profile)
        for row in protocol_evidence_by_run[run_dir]:
            if row.get("stage") in {"numerical-warmup", "fingerprint-warmup"}:
                report["jit_warmup_profiles"].append({
                    "run_id": process_info[run_dir].get("run_id"), "case": row.get("case"),
                    "mode": row.get("mode"), "stage": row.get("stage"),
                    "index": int(row["index"]), "jit_compilation_ms_delta": int(row["jit_compilation_ms_delta"]),
                    "allocated_bytes": int(row["allocated_bytes"]),
                })
        for row in invocation_evidence_by_run[run_dir]:
            report["generation_invocations"].append({
                "run_id": process_info[run_dir].get("run_id"), "case": row["case"],
                "mode": row["mode"], "regional_generator_invocations": int(row["regional_generator_invocations"]),
            })
        jfr_path = run_dir / "diagnostic.jfr"
        if jfr_path.is_file():
            jfr = shutil.which("jfr")
            if not jfr and os.environ.get("JAVA_HOME"):
                candidate = Path(os.environ["JAVA_HOME"]) / "bin/jfr"
                if candidate.is_file():
                    jfr = str(candidate)
            if jfr:
                summary = subprocess.run([jfr, "summary", str(jfr_path)], text=True,
                                         stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=False)
                selected = subprocess.run([jfr, "print", "--stack-depth", "8", "--events",
                    "jdk.ObjectAllocationSample,jdk.ExecutionSample,jdk.Compilation,jdk.GarbageCollection",
                    str(jfr_path)], text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=False)
                target = args.output_dir.resolve() / "jfr"
                target.mkdir(parents=True, exist_ok=True)
                (target / f"{process_info[run_dir].get('run_id')}-summary.txt").write_text(summary.stdout)
                (target / f"{process_info[run_dir].get('run_id')}-allocation-and-jit.txt").write_text(selected.stdout)
                report["jfr_diagnostics"].append({"run_id": process_info[run_dir].get("run_id"),
                    "summary_exit_code": summary.returncode, "selected_events_exit_code": selected.returncode,
                    "allocation_and_jit_path": f"jfr/{process_info[run_dir].get('run_id')}-allocation-and-jit.txt"})
            else:
                report["jfr_diagnostics"].append({"run_id": process_info[run_dir].get("run_id"),
                                                  "status": "jfr CLI unavailable on local analysis host"})

    host_approval = result_root / "host-qualification-approval.txt"
    if host_approval.is_file():
        approval = read_properties(host_approval)
        report["host_qualification"] = approval.get("host_qualification", "INVALID_APPROVAL")
        if approval.get("platform") != args.platform or approval.get("release_id") != args.release_id:
            report["host_qualification"] = "INVALID_APPROVAL"
        else:
            expected_host_hash = approval.get("host_report_sha256", "")
            host_reports = list(result_root.glob("host-preflight-*.txt"))
            if not expected_host_hash or not any(sha256_file(path) == expected_host_hash for path in host_reports):
                report["host_qualification"] = "INVALID_APPROVAL"

    attempted_rounds = []
    for path, info in process_info.items():
        if info.get("phase") != "repeatability" or info.get("revision_role") != "C":
            continue
        run_id = str(info.get("run_id", ""))
        round_id = 2 if "preflight-C-r2-" in run_id else 1
        attempted_rounds.append(round_id)
    latest_repeatability_round = max(attempted_rounds, default=1)
    preflight_dirs = [path for path, info in process_info.items()
                      if info.get("phase") == "repeatability" and info.get("revision_role") == "C"
                      and path in all_samples and (2 if "preflight-C-r2-" in str(info.get("run_id", "")) else 1)
                      == latest_repeatability_round]
    report["repeatability_round"] = latest_repeatability_round
    report["repeatability_round_successes"] = len(preflight_dirs)
    preflight_medians = [process_medians(all_samples[path]) for path in preflight_dirs]
    repeatability_ok, repeatability_details = repeatability_gate(preflight_medians, 0.05)
    report["repeatability_details"] = repeatability_details
    report["repeatability"] = classify_preflight(repeatability_details)
    if len(preflight_dirs) == 3 and repeatability_ok:
        report["repeatability"] = "PASS"
    elif len(preflight_dirs) < 3:
        report["repeatability"] = "INCOMPLETE"
    else:
        report["repeatability"] = "FAIL"

    fingerprint_values: dict[str, set[str]] = {}
    for rows in all_samples.values():
        for row in rows:
            fingerprint_values.setdefault(row["case"], set()).add(row["fingerprint"])
    fingerprint_mismatches = {case: [{"kind": "runtime-evidence", "values": sorted(values)}]
                              for case, values in fingerprint_values.items() if len(values) != 1}
    canonical_hashes = {}
    for run_dir, hashes in field_hashes_by_run.items():
        for key, digest in hashes.items():
            prior = canonical_hashes.get(key)
            if prior is not None and prior[0] != digest:
                fingerprint_mismatches.setdefault(key[0], []).append({
                    "kind": "field-hash", "identity": list(key), "previous_run": prior[1],
                    "previous_sha256": prior[0], "observed_run": process_info[run_dir].get("run_id"),
                    "observed_sha256": digest,
                })
            else:
                canonical_hashes[key] = (digest, process_info[run_dir].get("run_id"))
    report["fingerprints"] = "PASS" if not fingerprint_mismatches and canonical_hashes else "FAIL_OR_INCOMPLETE"
    report["fingerprint_mismatches"] = fingerprint_mismatches
    report["field_hash_records_compared"] = len(canonical_hashes)

    comparison_runs = {path: info for path, info in process_info.items() if info.get("phase") == "comparison"}
    valid_comparison_dirs = [path for path in comparison_runs if path in all_samples]
    if not valid_comparison_dirs:
        if report["host_qualification"] != "PASS":
            report["comparison"] = "BLOCKED_HOST"
        elif report["repeatability"] == "FAIL":
            report["comparison"] = "BLOCKED_REPEATABILITY"
    block_runs: dict[tuple[str, str], Path] = {}
    for path in valid_comparison_dirs:
        info = comparison_runs[path]
        block = info.get("block_id")
        role = info.get("revision_role")
        if block and role:
            key = (block, role)
            if key in block_runs:
                report["invalid_attempts"].append({"run_id": info.get("run_id"),
                    "reasons": [f"duplicate comparison role for matched block {block}"]})
            else:
                block_runs[key] = path

    strong_regression = False
    if len(valid_comparison_dirs) == 18:
        expected_pairs = {(order, role) for order in REVISION_ORDERS for role in order}
        if report["host_qualification"] != "PASS":
            report["comparison"] = "BLOCKED_HOST"
        elif report["repeatability"] != "PASS":
            report["comparison"] = "BLOCKED_REPEATABILITY"
        elif set(block_runs) != expected_pairs:
            report["comparison"] = "INVALID_BLOCKS"
        elif report["fingerprints"] != "PASS":
            report["comparison"] = "INVALID_FINGERPRINTS"
        else:
            ratio_data = []
            directions = (("B/A", "B", "A"), ("C/B", "C", "B"), ("C/A", "C", "A"))
            for case in CASE_NAMES:
                for mode in MODES:
                    for metric in ("wall_ms", "thread_cpu_ms", "allocated_bytes"):
                        for label, numerator, denominator in directions:
                            ratios = []
                            for order in REVISION_ORDERS:
                                num_path = block_runs[(order, numerator)]
                                den_path = block_runs[(order, denominator)]
                                num = process_medians(all_samples[num_path])[(case, mode, "metrics")][metric]
                                den = process_medians(all_samples[den_path])[(case, mode, "metrics")][metric]
                                ratios.append(num / den)
                            lo, hi = bootstrap_interval(ratios)
                            median = statistics.median(ratios)
                            row = {"case": case, "mode": mode, "metric": metric, "direction": label,
                                   "median_ratio": median, "ratios_by_order": dict(zip(REVISION_ORDERS, ratios)),
                                   "interval_95": [lo, hi],
                                   "median_gate": "PASS" if median <= 1.05 else "FAIL"}
                            if label == "C/A":
                                row["upper_95_gate"] = "PASS" if hi < 1.10 else "FAIL"
                            ratio_data.append(row)
            report["gate_rows"] = ratio_data
            medians_ok = all(row["median_gate"] == "PASS" for row in ratio_data)
            intervals_ok = all(row.get("upper_95_gate", "PASS") == "PASS" for row in ratio_data)
            report["comparison"] = "PASS" if medians_ok and intervals_ok else "FAIL_GATES"
    elif comparison_runs:
        report["comparison"] = f"INCOMPLETE ({len(valid_comparison_dirs)}/18 valid comparison processes)"

    report["successful_process_minutes"] = sum(
        float(info.get("protocol", {}).get("elapsed_seconds_upper_bound", 0)) / 60
        for path, info in process_info.items() if path in all_samples
    )
    manifest_process_minutes = sum(
        float(info.get("protocol", {}).get("elapsed_seconds_upper_bound", 0)) / 60
        for info in process_info.values()
    )
    budget_state = result_root / "budget-state.properties"
    if budget_state.is_file():
        saved = read_properties(budget_state).get("benchmark_process_minutes")
        report["process_minutes_including_invalid"] = float(saved) if saved is not None else manifest_process_minutes
    else:
        report["process_minutes_including_invalid"] = manifest_process_minutes
    if report["process_minutes_including_invalid"] > 120:
        report["invalid_attempts"].append({"run_id": "experiment-budget",
                                           "reasons": ["cumulative process time exceeds the 120-minute ceiling"]})
    report["experiment_budget"] = {
        "repeatability_successes": sum(1 for path, info in process_info.items()
                                        if info.get("phase") == "repeatability" and info.get("status") == "PASS" and path in all_samples),
        "comparison_successes": len(valid_comparison_dirs),
        "diagnostic_successes": sum(1 for info in process_info.values()
                                     if info.get("phase") == "diagnostic" and info.get("status") == "PASS"),
        "invalid_attempts": len(report["invalid_attempts"]),
        "successful_process_minutes": report["successful_process_minutes"],
        "process_minutes_including_invalid": report["process_minutes_including_invalid"],
        "limits": {"repeatability_successes": 6, "comparison_successes": 18,
                   "diagnostic_successes": 4, "invalid_attempts": 3, "minutes": 120},
    }

    report["performance_verdict"] = performance_verdict(
        report["host_qualification"], report["repeatability"], report["comparison"], strong_regression
    )

    output = args.output_dir.resolve()
    markdown = render_report(report)
    save_reports(output, report, markdown)
    if (report["repeatability"] == "PASS" and report["host_qualification"] == "PASS"
            and len(preflight_dirs) >= 3):
        harnesses = {read_properties(path / "runtime-environment.properties").get("harness_sha256")
                     for path in preflight_dirs}
        warmups = {process_info[path]["protocol"]["warmups"] for path in preflight_dirs}
        stabilization = {process_info[path]["protocol"]["stabilization_millis"] for path in preflight_dirs}
        if len(harnesses) == len(warmups) == len(stabilization) == 1:
            approval = output / "comparison-qualification-approval.txt"
            approval.write_text(
                "comparison_qualification=PASS\n"
                f"release_id={args.release_id}\nplatform={args.platform}\n"
                f"harness_sha256={next(iter(harnesses))}\n"
                f"warmups={next(iter(warmups))}\nstabilization_millis={next(iter(stabilization))}\n"
                f"preflight_analysis_sha256={sha256_file(output / 'analysis.json')}\n"
            )
    print(markdown)
    return 0


def render_report(report: dict) -> str:
    lines = [
        "# VPS routing benchmark analysis", "",
        f"- Release: `{report['release_id']}` ({report['platform']})",
        f"- Historical 3B.4a.4.1b.2 verdict: `{report['historical_verdict']}`",
        f"- Host qualification: `{report['host_qualification']}`",
        f"- C-only repeatability: `{report['repeatability']}`",
        f"- A/B/C comparison: `{report['comparison']}`",
        f"- Performance verdict: `{report['performance_verdict']}`",
        f"- Cross-revision fingerprints: `{report['fingerprints']}`", "",
        "## Evidence", "",
        f"Valid run manifests: {sum(row['valid'] for row in report['runs'])}; invalid attempts retained: {len(report['invalid_attempts'])}.",
        f"Successful benchmark-process time: {report.get('successful_process_minutes', 0):.2f} minutes.",
        "Unavailable telemetry is reported as unavailable and is never treated as zero.", "",
    ]
    if report.get("gate_rows"):
        lines += ["## Per-scenario gates", "", "| Scenario | Mode | Metric | Direction | Median ratio | 95% interval | Gate |",
                  "|---|---|---|---|---:|---:|---|"]
        for row in report["gate_rows"]:
            lo, hi = row["interval_95"]
            gate = row["median_gate"]
            if "upper_95_gate" in row:
                gate += f" / C/A upper {row['upper_95_gate']}"
            lines.append(f"| {row['case']} | {row['mode']} | {row['metric']} | {row['direction']} | "
                         f"{row['median_ratio']:.4f} | [{lo:.4f}, {hi:.4f}] | {gate} |")
        lines.append("")
    if report["telemetry_notes"]:
        lines += ["## Telemetry limitations", ""]
        for item in report["telemetry_notes"]:
            lines.append(f"- {item['run_id']}: unavailable fields {', '.join(item['missing_fields'])}.")
        lines.append("")
    if report["invalid_attempts"]:
        lines += ["## Invalid attempts retained", ""]
        for item in report["invalid_attempts"]:
            lines.append(f"- {item.get('run_id', item.get('run'))}: {'; '.join(item['reasons'])}")
        lines.append("")
    if report.get("fingerprint_mismatches"):
        lines += ["## Fingerprint differences", ""]
        for case, values in report["fingerprint_mismatches"].items():
            lines.append(f"- {case}: {len(values)} distinct fingerprints were observed.")
        lines.append("")
    lines += [
        "## Statistical contract", "",
        "Independent units are JVM processes and matched order blocks. Ratios compare per-process medians. "
        "The 95% interval uses a 20,000-draw paired-block bootstrap with seed `0x341B2` and linear quantiles. "
        "Six blocks still provide a small sample; intervals are coarse. No macOS measurements are pooled with Linux results.", "",
        "The historical performance verdict is retained above and is not changed by infrastructure preparation.", "",
    ]
    return "\n".join(lines)


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--results-dir", type=Path)
    parser.add_argument("--output-dir", type=Path, default=Path("analysis"))
    parser.add_argument("--release-dir", type=Path)
    parser.add_argument("--release-id")
    parser.add_argument("--platform", choices=("linux/amd64", "linux/arm64"))
    parser.add_argument("--approve-host-report", type=Path)
    parser.add_argument("--approve-repeatability-adjustment", type=Path)
    parser.add_argument("--adjustment-note", type=Path)
    parser.add_argument("--adjusted-warmups", type=int)
    parser.add_argument("--adjusted-stabilization-millis", type=int)
    parser.add_argument("--host-decision", choices=("PASS", "BLOCKED"))
    parser.add_argument("--approval-output", type=Path, default=Path("host-qualification-approval.txt"))
    return parser


def main() -> int:
    args = build_parser().parse_args()
    try:
        if args.approve_host_report:
            if not all((args.host_decision, args.platform, args.release_id)):
                raise ValidationError("host approval requires --host-decision, --platform, and --release-id")
            return approve_host(args)
        if args.approve_repeatability_adjustment:
            if (not all((args.adjustment_note, args.release_id, args.platform))
                    or args.adjusted_warmups is None or args.adjusted_stabilization_millis is None):
                raise ValidationError("repeatability adjustment approval requires a note, release id, platform, warm-ups, and stabilization")
            return approve_repeatability_adjustment(args)
        if not all((args.results_dir, args.release_id, args.platform)):
            raise ValidationError("analysis requires --results-dir, --release-id, and --platform")
        return analyze(args)
    except (ValidationError, OSError, KeyError, ValueError) as error:
        print(f"analysis failed: {error}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
