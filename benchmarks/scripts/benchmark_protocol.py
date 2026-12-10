#!/usr/bin/env python3
"""Validation and analysis primitives for the permanent regional benchmark."""

from __future__ import annotations

import csv
import gzip
import hashlib
import json
import math
import random
import re
import statistics
import tarfile
import zipfile
from pathlib import Path, PurePosixPath
from typing import Iterable

REVISIONS = {
    "A": "1cda2f3f971046b155b29a137e386b7f55fd5db5",
    "B": "225387939ac40d6a95321e5d8b4088a786a26f89",
    "C": "08661c4dc1f9e730826fab9a6a65d7560fe43e43",
}
REVISION_ORDERS = ("ABC", "BCA", "CAB", "ACB", "CBA", "BAC")
CASE_NAMES = (
    "qualified-lake-free",
    "spatial-transit",
    "adaptive-routing",
    "lake-bearing-scoped-balance",
    "known-unsatisfied",
)
MODES = ("uncached", "shared-contracts")
FIELD_COMPONENTS = frozenset({
    "adaptive_refinement",
    "drainage_and_destinations",
    "lake_geometry_and_bathymetry",
    "lake_network_and_transfers",
    "physical_ports_and_connectors",
    "run_identity",
    "terrain_and_sources",
})
SAMPLE_FIELDS = (
    "case", "seed", "region", "mode", "status", "sample", "nanos", "allocated_bytes",
    "heap_used_bytes", "gc_count", "gc_time_ms", "rss_bytes", "sample_start_epoch_ms",
    "sample_end_epoch_ms", "jvm_uptime_start_ms", "jvm_uptime_end_ms", "thread_cpu_nanos",
    "process_cpu_nanos", "jit_compilation_ms_delta", "benchmark_pid", "fingerprint",
    "qualification_note",
)


class ValidationError(ValueError):
    """Raised when release or result evidence is incomplete or inconsistent."""


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def _safe_relative_path(value: str) -> PurePosixPath:
    path = PurePosixPath(value)
    if path.is_absolute() or not value or any(part in {"", ".", ".."} for part in path.parts):
        raise ValidationError(f"unsafe payload path: {value!r}")
    return path


def validate_protocol(protocol: dict) -> None:
    limits = protocol.get("budget", {})
    expected_limits = {
        "preflight_successes": 6,
        "comparison_processes": 18,
        "diagnostic_processes": 4,
        "invalid_replacements": 3,
        "cumulative_process_minutes": 120,
    }
    if limits != expected_limits:
        raise ValidationError("experiment budget must preserve the approved finite ceilings")
    if protocol.get("revision_orders") != list(REVISION_ORDERS):
        raise ValidationError("counterbalanced revision order is incomplete or changed")
    thresholds = protocol.get("acceptance", {})
    if (thresholds.get("median_ratio_max") != 1.05 or
            thresholds.get("final_ca_upper_95_max_exclusive") != 1.10):
        raise ValidationError("performance thresholds differ from the accepted policy")
    if protocol.get("modes") != list(MODES):
        raise ValidationError("both established generation modes must be retained")
    if protocol.get("research_export") != {
        "mode": "FULL", "budget_bytes": 67_108_864,
        "required_persisted_rows": "all requested timed measurements", "truncation_allowed": False,
    }:
        raise ValidationError("full raw research evidence export and its finite byte budget are mandatory")
    if protocol.get("cases") != list(CASE_NAMES):
        raise ValidationError("the regional routing corpus is incomplete or reordered")
    warmup = protocol.get("warmup", {})
    if not (1 <= warmup.get("initial_candidate", 0) <= warmup.get("maximum", 0) <= 200):
        raise ValidationError("warm-up must have an explicit positive candidate and finite upper bound")
    if not (1 <= protocol.get("samples_per_case_mode", 0) <= 100):
        raise ValidationError("sample count must be bounded")


def validate_manifest(root: Path, manifest: dict, expected_platform: str | None = None) -> None:
    if manifest.get("schema_version") != 1:
        raise ValidationError("unsupported release manifest schema")
    if manifest.get("revisions") != REVISIONS:
        raise ValidationError("release source revision identities do not match A/B/C")
    platform = manifest.get("platform")
    if platform not in {"linux/amd64", "linux/arm64"}:
        raise ValidationError(f"unsupported or missing target platform: {platform!r}")
    if expected_platform and platform != expected_platform:
        raise ValidationError(f"target platform mismatch: {platform} != {expected_platform}")
    if manifest.get("execution_mode") != "direct-jvm":
        raise ValidationError("release must use direct JVM execution")
    runtime = manifest.get("runtime", {})
    if runtime.get("jdk_distribution") != "Amazon Corretto" or runtime.get("jdk_version") != "23.0.2":
        raise ValidationError("all revisions must use the pinned Corretto 23.0.2 runtime")
    jdk_archive = runtime.get("jdk_archive", "")
    _safe_relative_path(jdk_archive)
    if not re.fullmatch(r"[0-9a-f]{64}", runtime.get("jdk_sha256", "")):
        raise ValidationError("the target-native JDK archive must have a pinned SHA-256")
    if manifest.get("payloads", {}).get(jdk_archive) != runtime.get("jdk_sha256"):
        raise ValidationError("the JDK archive checksum is not present in the release payload inventory")
    if manifest.get("execution_policy", {}).get("container") != "none":
        raise ValidationError("execution policy must state that the release runs without a container")
    if runtime.get("jvm_options") != ["-Xms512m", "-Xmx2g", "-XX:+UseG1GC", "-XX:ActiveProcessorCount=6"]:
        raise ValidationError("the common direct JVM settings differ from the frozen policy")
    if (runtime.get("research_export_mode") != "FULL"
            or runtime.get("research_export_budget_bytes") != 67_108_864):
        raise ValidationError("the frozen release must require complete raw evidence with a bounded 64 MiB export budget")
    payloads = manifest.get("payloads")
    if not isinstance(payloads, dict) or not payloads:
        raise ValidationError("manifest payload list is empty")
    for relative, expected in payloads.items():
        path = _safe_relative_path(relative)
        target = root.joinpath(*path.parts)
        try:
            target.resolve(strict=True).relative_to(root.resolve(strict=True))
        except (OSError, ValueError) as error:
            raise ValidationError(f"payload is missing or escapes release root: {relative}") from error
        if not target.is_file():
            raise ValidationError(f"payload is not a regular file: {relative}")
        if sha256_file(target) != expected:
            raise ValidationError(f"payload checksum mismatch: {relative}")
    for role, revision in REVISIONS.items():
        identity_path = root / "revisions" / role / "revision.json"
        if not identity_path.is_file():
            raise ValidationError(f"missing revision identity for {role}")
        identity = json.loads(identity_path.read_text())
        if identity.get("revision") != revision or identity.get("role") != role:
            raise ValidationError(f"incorrect revision identity for {role}")
        if identity.get("harness_sha256") != manifest.get("harness_sha256"):
            raise ValidationError(f"A/B/C harness identity differs for {role}")
        class_hashes = identity.get("class_sha256", {})
        for class_name in ("com.dungeonMaster.geography.RegionalTerrainGenerator",
                           "com.dungeonMaster.terrainresearch.Phase3A4bRuntimeBenchmark"):
            if not re.fullmatch(r"[0-9a-f]{64}", class_hashes.get(class_name, "")):
                raise ValidationError(f"missing or invalid production class identity for {role}: {class_name}")
        workspace_hash = class_hashes.get("com.dungeonMaster.geography.regionalstage.RegionalRoutingWorkspace")
        if workspace_hash != "NOT_PRESENT" and not re.fullmatch(r"[0-9a-f]{64}", workspace_hash or ""):
            raise ValidationError(f"invalid routing workspace class identity for {role}")
        revision_dir = root / "revisions" / role
        classpath_file = revision_dir / "runtime/classpath.txt"
        properties_file = revision_dir / "revision.properties"
        if not classpath_file.is_file() or not properties_file.is_file():
            raise ValidationError(f"portable runtime metadata is missing for {role}")
        properties = dict(line.split("=", 1) for line in properties_file.read_text().splitlines() if "=" in line)
        if properties.get("role") != role or properties.get("revision") != revision or properties.get("harness_sha256") != manifest.get("harness_sha256"):
            raise ValidationError(f"revision properties differ from manifest for {role}")
        entries = classpath_file.read_text().strip().split(":")
        if not entries:
            raise ValidationError(f"runtime classpath is empty for {role}")
        resolved_entries = []
        for entry in entries:
            relative = _safe_relative_path(entry)
            target = revision_dir / "runtime" / Path(*relative.parts)
            try:
                target.resolve(strict=True).relative_to(revision_dir.resolve(strict=True))
            except (OSError, ValueError) as error:
                raise ValidationError(f"runtime classpath entry is missing or unsafe for {role}: {entry}") from error
            if not target.is_dir() and not target.is_file():
                raise ValidationError(f"runtime classpath entry is not a file or directory for {role}: {entry}")
            resolved_entries.append(target)
            artifact_files = target.rglob("*") if target.is_dir() else (target,)
            for artifact in artifact_files:
                if artifact.is_file() and artifact.relative_to(root).as_posix() not in payloads:
                    raise ValidationError(f"runtime classpath payload is not checksummed for {role}: {artifact}")
        for class_name, expected_hash in class_hashes.items():
            resource = class_name.replace(".", "/") + ".class"
            actual_hash = None
            for entry in resolved_entries:
                try:
                    if entry.is_dir():
                        class_file = entry / resource
                        if class_file.is_file():
                            actual_hash = hashlib.sha256(class_file.read_bytes()).hexdigest()
                            break
                    else:
                        with zipfile.ZipFile(entry) as archive:
                            if resource in archive.namelist():
                                actual_hash = hashlib.sha256(archive.read(resource)).hexdigest()
                                break
                except (OSError, zipfile.BadZipFile, KeyError) as error:
                    raise ValidationError(f"could not inspect classpath entry for {role}: {entry}") from error
            if expected_hash == "NOT_PRESENT":
                if actual_hash is not None:
                    raise ValidationError(f"class marked absent is present in runtime for {role}: {class_name}")
            elif actual_hash != expected_hash:
                raise ValidationError(f"runtime class identity mismatch for {role}: {class_name}")


def validate_result_archive(archive: Path) -> None:
    try:
        with tarfile.open(archive, "r:gz") as handle:
            names = set()
            for member in handle.getmembers():
                path = PurePosixPath(member.name)
                if path.is_absolute() or ".." in path.parts:
                    raise ValidationError(f"unsafe archive member: {member.name}")
                if member.issym() or member.islnk() or member.isdev():
                    raise ValidationError(f"unsupported archive member type: {member.name}")
                if member.name in names:
                    raise ValidationError(f"duplicate archive member: {member.name}")
                names.add(member.name)
            if not names:
                raise ValidationError("result archive is empty")
    except (tarfile.TarError, OSError) as error:
        raise ValidationError(f"unreadable result archive: {error}") from error


def verify_result_archive(archive: Path, checksum_file: Path | None = None) -> str:
    archive = archive.resolve(strict=True)
    checksum_file = (checksum_file or archive.with_name(archive.name + ".sha256")).resolve(strict=True)
    try:
        expected, filename = checksum_file.read_text().split(maxsplit=1)
    except (OSError, ValueError) as error:
        raise ValidationError("archive checksum sidecar is missing or malformed") from error
    filename = filename.strip().lstrip("*")
    if filename != archive.name or not re.fullmatch(r"[0-9a-f]{64}", expected):
        raise ValidationError("archive checksum sidecar names a different file or has an invalid digest")
    actual = sha256_file(archive)
    if actual != expected:
        raise ValidationError("archive checksum does not match the downloaded file")
    validate_result_archive(archive)
    return actual


def validate_payload_checksums(root: Path, checksum_file: Path | None = None, require_complete: bool = False) -> None:
    checksums = checksum_file or root / "payloads.sha256"
    if not checksums.is_file():
        raise ValidationError(f"payload checksum list is missing: {checksums}")
    listed = set()
    for line in checksums.read_text().splitlines():
        if not line.strip():
            continue
        try:
            expected, relative = line.split(maxsplit=1)
            relative = relative.lstrip("*").strip()
            safe = _safe_relative_path(relative.removeprefix("./"))
        except (ValueError, ValidationError) as error:
            raise ValidationError(f"malformed checksum row: {line!r}") from error
        path = root.joinpath(*safe.parts)
        try:
            path.resolve(strict=True).relative_to(root.resolve(strict=True))
        except (OSError, ValueError) as error:
            raise ValidationError(f"checksum payload missing or outside root: {relative}") from error
        if not path.is_file() or sha256_file(path) != expected:
            raise ValidationError(f"result payload checksum mismatch: {relative}")
        listed.add(safe.as_posix())
    if require_complete:
        excluded = {checksums.resolve(strict=True).relative_to(root.resolve(strict=True)).as_posix(),
                    "manifest.json", "manifest.sha256"}
        actual = {path.relative_to(root).as_posix() for path in root.rglob("*") if path.is_file()} - excluded
        if actual != listed:
            missing = sorted(actual - listed)
            extra = sorted(listed - actual)
            raise ValidationError(f"payload checksum inventory is incomplete (unlisted={missing}, missing={extra})")


def classify_run(status: str, exit_code: int | None, missing_evidence: Iterable[str] = ()) -> list[str]:
    reasons = []
    if status != "PASS":
        reasons.append(f"run status is {status}")
    if exit_code != 0:
        reasons.append(f"run exit code is {exit_code}")
    missing = list(missing_evidence)
    if missing:
        reasons.append("missing required evidence: " + ", ".join(sorted(missing)))
    return reasons


def telemetry_missing_keys(rows: Iterable[dict[str, str]]) -> list[str]:
    rows = list(rows)
    if not rows:
        return ["telemetry_file_empty"]
    return sorted({row.get("key", "unknown") for row in rows
                   if row.get("value") in {"UNAVAILABLE", "NA", ""}})


def comparison_schedule() -> list[tuple[str, str]]:
    return [(order, role) for order in REVISION_ORDERS for role in order]


def parse_runtime_samples(path: Path) -> list[dict[str, str]]:
    opener = gzip.open if path.suffix == ".gz" else open
    with opener(path, "rt", newline="", encoding="utf-8") as stream:
        first = stream.readline()
        if not first:
            raise ValidationError(f"empty runtime evidence: {path}")
        stream.seek(0)
        if first.startswith("case,"):
            reader = csv.DictReader(stream)
        else:
            reader = csv.DictReader(stream, fieldnames=SAMPLE_FIELDS)
        rows = [row for row in reader if row.get("mode") in MODES]
    if not rows:
        raise ValidationError(f"no generation samples found: {path}")
    for row in rows:
        for field in ("nanos", "allocated_bytes", "thread_cpu_nanos", "process_cpu_nanos"):
            try:
                if int(row[field]) < 0:
                    raise ValueError
            except (KeyError, TypeError, ValueError) as error:
                raise ValidationError(f"invalid {field} in runtime evidence") from error
        status = row.get("status")
        if status != "PASS" and not (row.get("case") == "known-unsatisfied" and status == "UNSATISFIED_CONSTRAINTS"):
            raise ValidationError("benchmark output contains a non-PASS generation sample outside the preserved RG05 restriction")
        if not row.get("fingerprint"):
            raise ValidationError("benchmark sample is missing a physical field fingerprint")
    return rows


def parse_field_hashes(path: Path) -> dict[tuple[str, str, str, str, int, str], str]:
    required = {"case", "seed", "region", "mode", "sample", "component", "sha256"}
    hashes = {}
    with path.open(newline="", encoding="utf-8") as stream:
        reader = csv.DictReader(stream)
        if not reader.fieldnames or not required.issubset(reader.fieldnames):
            raise ValidationError("field-hash CSV is missing required columns")
        for row in reader:
            try:
                key = (row["case"], row["seed"], row["region"], row["mode"], int(row["sample"]), row["component"])
                digest = row["sha256"]
            except (KeyError, TypeError, ValueError) as error:
                raise ValidationError("field-hash CSV contains a malformed row") from error
            if key[3] not in MODES or not key[0] or not key[5]:
                raise ValidationError("field-hash CSV contains an unknown mode or empty identity")
            if not re.fullmatch(r"[0-9a-f]{64}", digest or ""):
                raise ValidationError(f"field-hash CSV contains an invalid SHA-256 for {key}")
            if key in hashes:
                raise ValidationError(f"field-hash CSV contains a duplicate identity: {key}")
            hashes[key] = digest
    if not hashes:
        raise ValidationError("field-hash CSV contains no rows")
    return hashes


def process_medians(rows: Iterable[dict[str, str]]) -> dict[tuple[str, str, str], dict[str, float]]:
    grouped: dict[tuple[str, str], list[dict[str, str]]] = {}
    for row in rows:
        grouped.setdefault((row["case"], row["mode"]), []).append(row)
    result: dict[tuple[str, str, str], dict[str, float]] = {}
    fields = {
        "wall_ms": lambda row: int(row["nanos"]) / 1e6,
        "thread_cpu_ms": lambda row: int(row["thread_cpu_nanos"]) / 1e6,
        "allocated_bytes": lambda row: float(row["allocated_bytes"]),
    }
    for (case, mode), samples in grouped.items():
        result[(case, mode, "metrics")] = {
            metric: statistics.median(extract(row) for row in samples)
            for metric, extract in fields.items()
        }
    return result


def repeatability_gate(processes: list[dict[tuple[str, str, str], dict[str, float]]],
                       signal: float = 0.05) -> tuple[bool, list[dict]]:
    if len(processes) < 3:
        return False, [{"status": "INCOMPLETE", "successful_processes": len(processes)}]
    keys = set(processes[0])
    if any(set(process) != keys for process in processes[1:]):
        return False, [{"status": "INCOMPLETE", "reason": "scenario/mode coverage differs"}]
    details = []
    passed = True
    for key in sorted(keys):
        for metric in ("wall_ms", "thread_cpu_ms", "allocated_bytes"):
            values = [process[key][metric] for process in processes]
            relative_spread = max(values) / min(values) - 1 if min(values) > 0 else math.inf
            ok = relative_spread <= signal
            passed &= ok
            details.append({"case": key[0], "mode": key[1], "metric": metric,
                            "relative_spread": relative_spread, "limit": signal,
                            "status": "PASS" if ok else "FAIL"})
    return passed, details


def bootstrap_interval(values: list[float], draws: int = 20_000,
                       seed: int = 0x341B2) -> tuple[float, float]:
    if not values:
        raise ValidationError("cannot bootstrap an empty matched sample")
    rng = random.Random(seed)
    medians = sorted(statistics.median(rng.choices(values, k=len(values))) for _ in range(draws))
    def linear_quantile(fraction: float) -> float:
        position = fraction * (len(medians) - 1)
        low = math.floor(position)
        high = math.ceil(position)
        return medians[low] + (medians[high] - medians[low]) * (position - low)

    lo = linear_quantile(0.025)
    hi = linear_quantile(0.975)
    return lo, hi


def classify_preflight(details: list[dict]) -> str:
    if not details or any(row.get("status") == "INCOMPLETE" for row in details):
        return "INCOMPLETE"
    return "PASS" if all(row.get("status") == "PASS" for row in details) else "FAIL"


def enforce_budget(state: dict, phase: str, successful: bool, process_seconds: float) -> None:
    limits = {
        "preflight": 6,
        "repeatability": 6,
        "comparison": 18,
        "diagnostic": 4,
        "invalid": 3,
    }
    key = {"preflight": "preflight_processes", "repeatability": "preflight_processes", "comparison": "comparison_processes",
           "diagnostic": "diagnostic_processes", "invalid": "invalid_attempts"}.get(phase)
    if key is None:
        raise ValidationError(f"unknown experiment phase: {phase}")
    current = int(state.get(key, 0))
    ceiling = limits[phase]
    if successful and current >= ceiling:
        raise ValidationError(f"{phase} process ceiling reached ({ceiling})")
    next_minutes = float(state.get("benchmark_process_minutes", 0)) + process_seconds / 60
    if next_minutes > 120:
        raise ValidationError("cumulative benchmark-process budget exceeded (120 minutes)")
    if not successful and int(state.get("invalid_attempts", 0)) >= limits["invalid"]:
        raise ValidationError("invalid-attempt replacement ceiling reached (3)")
    if successful:
        state[key] = current + 1
    state["benchmark_process_minutes"] = next_minutes
    if successful:
        return
    else:
        state["invalid_attempts"] = int(state.get("invalid_attempts", 0)) + 1

