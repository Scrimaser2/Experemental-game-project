from __future__ import annotations

import csv
import gzip
import hashlib
import io
import json
from pathlib import Path
import sys
import tarfile
import tempfile
import unittest

SCRIPTS = Path(__file__).resolve().parents[1] / "scripts"
sys.path.insert(0, str(SCRIPTS))

from benchmark_protocol import (  # noqa: E402
    REVISIONS,
    ValidationError,
    bootstrap_interval,
    classify_preflight,
    classify_run,
    comparison_schedule,
    enforce_budget,
    parse_runtime_samples,
    parse_field_hashes,
    process_medians,
    repeatability_gate,
    sha256_file,
    telemetry_missing_keys,
    validate_manifest,
    validate_payload_checksums,
    validate_protocol,
    validate_result_archive,
    verify_result_archive,
)


def make_protocol() -> dict:
    return json.loads((Path(__file__).resolve().parents[1] / "execution-protocol.json").read_text())


def make_manifest(root: Path) -> dict:
    payload = root / "README.txt"
    payload.write_text("verified payload\n")
    jdk = root / "runtime/amazon-corretto-23.0.2.7.1-linux-x64.tar.gz"
    jdk.parent.mkdir(parents=True, exist_ok=True)
    jdk.write_bytes(b"mock pinned JDK bytes for manifest unit test")
    (root / "revisions").mkdir()
    revisions = {}
    for role, revision in REVISIONS.items():
        directory = root / "revisions" / role
        directory.mkdir()
        runtime = directory / "runtime"
        (runtime / "classes").mkdir(parents=True)
        classes = runtime / "classes"
        generator_bytes = f"generator-{role}".encode()
        harness_bytes = b"common-harness"
        (classes / "com/dungeonMaster/geography").mkdir(parents=True)
        (classes / "com/dungeonMaster/terrainresearch").mkdir(parents=True)
        (classes / "com/dungeonMaster/geography/RegionalTerrainGenerator.class").write_bytes(generator_bytes)
        (classes / "com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.class").write_bytes(harness_bytes)
        workspace_hash = "NOT_PRESENT"
        if role != "A":
            workspace_bytes = f"workspace-{role}".encode()
            workspace = classes / "com/dungeonMaster/geography/regionalstage/RegionalRoutingWorkspace.class"
            workspace.parent.mkdir(parents=True)
            workspace.write_bytes(workspace_bytes)
            workspace_hash = hashlib.sha256(workspace_bytes).hexdigest()
        (runtime / "classpath.txt").write_text("classes\n")
        (directory / "revision.properties").write_text(
            f"role={role}\nrevision={revision}\nharness_sha256={'a' * 64}\n"
        )
        identity = {
            "role": role,
            "revision": revision,
            "harness_sha256": "a" * 64,
            "class_sha256": {
                "com.dungeonMaster.geography.RegionalTerrainGenerator": hashlib.sha256(generator_bytes).hexdigest(),
                "com.dungeonMaster.geography.regionalstage.RegionalRoutingWorkspace": workspace_hash,
                "com.dungeonMaster.terrainresearch.Phase3A4bRuntimeBenchmark": hashlib.sha256(harness_bytes).hexdigest(),
            },
        }
        (directory / "revision.json").write_text(json.dumps(identity))
        revisions[role] = revision
    payloads = {"README.txt": sha256_file(payload), jdk.relative_to(root).as_posix(): sha256_file(jdk)}
    for path in root.rglob("*"):
        if path.is_file() and path.name != "README.txt":
            payloads[path.relative_to(root).as_posix()] = sha256_file(path)
    return {
        "schema_version": 1,
        "release_id": "rpg-benchmark-phase3b4a41b3-20261210T120000Z-aaaaaaaaaaaa",
        "platform": "linux/amd64",
        "execution_mode": "direct-jvm",
        "revisions": revisions,
        "harness_sha256": "a" * 64,
        "runtime": {
            "jdk_distribution": "Amazon Corretto",
            "jdk_version": "23.0.2",
            "jdk_archive": jdk.relative_to(root).as_posix(),
            "jdk_sha256": sha256_file(jdk),
            "jvm_options": ["-Xms512m", "-Xmx2g", "-XX:+UseG1GC", "-XX:ActiveProcessorCount=6"],
            "research_export_mode": "FULL",
            "research_export_budget_bytes": 67_108_864,
        },
        "execution_policy": {"container": "none"},
        "payloads": payloads,
    }


class BenchmarkProtocolTests(unittest.TestCase):
    def test_checked_in_protocol_preserves_orders_limits_and_thresholds(self) -> None:
        validate_protocol(make_protocol())
        self.assertEqual(len(comparison_schedule()), 18)
        self.assertEqual(comparison_schedule()[:3], [("ABC", "A"), ("ABC", "B"), ("ABC", "C")])
        self.assertEqual(comparison_schedule()[-3:], [("BAC", "B"), ("BAC", "A"), ("BAC", "C")])

    def test_protocol_rejects_weakened_performance_gate(self) -> None:
        protocol = make_protocol()
        protocol["acceptance"]["median_ratio_max"] = 1.06
        with self.assertRaises(ValidationError):
            validate_protocol(protocol)

    def test_protocol_rejects_unbounded_warmup_and_incomplete_schedule(self) -> None:
        protocol = make_protocol()
        protocol["warmup"]["maximum"] = 100_000
        with self.assertRaises(ValidationError):
            validate_protocol(protocol)
        protocol = make_protocol()
        protocol["revision_orders"].pop()
        with self.assertRaises(ValidationError):
            validate_protocol(protocol)

    def test_release_manifest_checks_revision_identity_and_payload_hashes(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            manifest = make_manifest(root)
            validate_manifest(root, manifest, "linux/amd64")
            (root / "README.txt").write_text("tampered\n")
            with self.assertRaisesRegex(ValidationError, "checksum mismatch"):
                validate_manifest(root, manifest, "linux/amd64")

    def test_release_manifest_rejects_unsafe_paths_and_platform_mismatch(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            manifest = make_manifest(root)
            manifest["payloads"] = {"../outside": "0" * 64}
            with self.assertRaises(ValidationError):
                validate_manifest(root, manifest)
            second = root / "second"
            second.mkdir()
            manifest = make_manifest(second)
            with self.assertRaisesRegex(ValidationError, "platform mismatch"):
                validate_manifest(second, manifest, "linux/arm64")

    def test_release_manifest_requires_full_bounded_evidence_export(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            manifest = make_manifest(root)
            manifest["runtime"]["research_export_mode"] = "SUMMARY"
            with self.assertRaisesRegex(ValidationError, "complete raw evidence"):
                validate_manifest(root, manifest)

    def test_release_manifest_requires_common_harness_and_portable_runtime_entries(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            manifest = make_manifest(root)
            identity_path = root / "revisions" / "B" / "revision.json"
            identity = json.loads(identity_path.read_text())
            identity["harness_sha256"] = "f" * 64
            identity_path.write_text(json.dumps(identity))
            manifest["payloads"][identity_path.relative_to(root).as_posix()] = sha256_file(identity_path)
            with self.assertRaisesRegex(ValidationError, "harness identity differs"):
                validate_manifest(root, manifest)

    def test_sha256_payload_list_validates_extracted_result_tree(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            sample = root / "runs" / "run" / "sample.csv"
            sample.parent.mkdir(parents=True)
            sample.write_text("one\n")
            (root / "payloads.sha256").write_text(f"{sha256_file(sample)}  ./runs/run/sample.csv\n")
            validate_payload_checksums(root)
            validate_payload_checksums(root, require_complete=True)
            (root / "unlisted.txt").write_text("not in checksum inventory\n")
            with self.assertRaisesRegex(ValidationError, "inventory is incomplete"):
                validate_payload_checksums(root, require_complete=True)
            (root / "unlisted.txt").unlink()
            sample.write_text("changed\n")
            with self.assertRaisesRegex(ValidationError, "checksum mismatch"):
                validate_payload_checksums(root)

    def test_runtime_samples_parse_with_and_without_header(self) -> None:
        fields = [
            "case", "seed", "region", "mode", "status", "sample", "nanos", "allocated_bytes",
            "heap_used_bytes", "gc_count", "gc_time_ms", "rss_bytes", "sample_start_epoch_ms",
            "sample_end_epoch_ms", "jvm_uptime_start_ms", "jvm_uptime_end_ms", "thread_cpu_nanos",
            "process_cpu_nanos", "jit_compilation_ms_delta", "benchmark_pid", "fingerprint", "qualification_note",
        ]
        row = ["adaptive-routing", "285101", "12:16", "uncached", "PASS", "0", "1000000", "2000",
               "1000", "0", "0", "4096", "1", "2", "1", "2", "800000", "900000", "0", "11", "hash", "ok"]
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "samples.csv.gz"
            with gzip.open(path, "wt", newline="") as stream:
                writer = csv.writer(stream)
                writer.writerow(fields)
                writer.writerow(row)
            parsed = parse_runtime_samples(path)
            self.assertEqual(parsed[0]["case"], "adaptive-routing")
            self.assertEqual(process_medians(parsed)[("adaptive-routing", "uncached", "metrics")]["wall_ms"], 1.0)

    def test_sample_parser_rejects_non_pass_and_missing_fingerprint(self) -> None:
        fields = [
            "case", "seed", "region", "mode", "status", "sample", "nanos", "allocated_bytes",
            "heap_used_bytes", "gc_count", "gc_time_ms", "rss_bytes", "sample_start_epoch_ms",
            "sample_end_epoch_ms", "jvm_uptime_start_ms", "jvm_uptime_end_ms", "thread_cpu_nanos",
            "process_cpu_nanos", "jit_compilation_ms_delta", "benchmark_pid", "fingerprint", "qualification_note",
        ]
        row = ["adaptive-routing", "285101", "12:16", "uncached", "FAILED", "0", "100", "200",
               "100", "0", "0", "-1", "1", "2", "1", "2", "80", "90", "0", "11", "hash", ""]
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "samples.csv"
            with path.open("w", newline="") as stream:
                writer = csv.writer(stream)
                writer.writerow(fields)
                writer.writerow(row)
            with self.assertRaisesRegex(ValidationError, "non-PASS"):
                parse_runtime_samples(path)

    def test_sample_parser_preserves_the_known_unsatisfied_restriction(self) -> None:
        header = (
            "case,seed,region,mode,status,sample,nanos,allocated_bytes,heap_used_bytes,gc_count,gc_time_ms,rss_bytes,"
            "sample_start_epoch_ms,sample_end_epoch_ms,jvm_uptime_start_ms,jvm_uptime_end_ms,thread_cpu_nanos,"
            "process_cpu_nanos,jit_compilation_ms_delta,benchmark_pid,fingerprint,qualification_note\n"
        )
        row = "known-unsatisfied,229668,12:16,uncached,UNSATISFIED_CONSTRAINTS,0,100,200,100,0,0,-1,1,2,1,2,80,90,0,11,hash,restricted\n"
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "samples.csv"
            path.write_text(header + row)
            parsed = parse_runtime_samples(path)
            self.assertEqual(len(parsed), 1)
            self.assertEqual(parsed[0]["status"], "UNSATISFIED_CONSTRAINTS")

    def test_field_hash_parser_checks_identity_digest_and_duplicates(self) -> None:
        header = "case,seed,region,mode,sample,component,sha256\n"
        row = "adaptive-routing,285101,12:16,uncached,0,terrain," + "a" * 64 + "\n"
        with tempfile.TemporaryDirectory() as temporary:
            path = Path(temporary) / "field-hashes.csv"
            path.write_text(header + row)
            parsed = parse_field_hashes(path)
            self.assertEqual(len(parsed), 1)
            self.assertEqual(next(iter(parsed.values())), "a" * 64)
            path.write_text(header + row + row)
            with self.assertRaisesRegex(ValidationError, "duplicate identity"):
                parse_field_hashes(path)
            path.write_text(header + row.replace("a" * 64, "not-a-hash") )
            with self.assertRaisesRegex(ValidationError, "invalid SHA-256"):
                parse_field_hashes(path)

    def test_repeatability_uses_independent_process_medians(self) -> None:
        key = ("adaptive-routing", "uncached", "metrics")
        passing = [{key: {"wall_ms": value, "thread_cpu_ms": value, "allocated_bytes": value}}
                   for value in (100.0, 102.0, 104.0)]
        passed, detail = repeatability_gate(passing, 0.05)
        self.assertTrue(passed)
        self.assertTrue(all(row["status"] == "PASS" for row in detail))
        failing = [{key: {"wall_ms": value, "thread_cpu_ms": value, "allocated_bytes": value}}
                   for value in (100.0, 106.0, 103.0)]
        passed, _ = repeatability_gate(failing, 0.05)
        self.assertFalse(passed)

    def test_small_sample_bootstrap_is_deterministic_and_linear(self) -> None:
        interval = bootstrap_interval([1.0, 2.0, 3.0], draws=1000)
        self.assertEqual(interval, bootstrap_interval([1.0, 2.0, 3.0], draws=1000))
        self.assertLessEqual(interval[0], 2.0)
        self.assertGreaterEqual(interval[1], 2.0)
        self.assertEqual(bootstrap_interval([4.0, 4.0, 4.0], draws=1000), (4.0, 4.0))

    def test_failed_repeatability_preflight_blocks_next_gate(self) -> None:
        self.assertEqual(classify_preflight([{"status": "FAIL"}]), "FAIL")
        self.assertEqual(classify_preflight([{"status": "INCOMPLETE"}]), "INCOMPLETE")
        self.assertEqual(classify_run("FAILED", 1, ["runtime-evidence.csv.gz"]),
                         ["run status is FAILED", "run exit code is 1",
                          "missing required evidence: runtime-evidence.csv.gz"])

    def test_unavailable_telemetry_is_not_a_measured_zero(self) -> None:
        missing = telemetry_missing_keys([
            {"key": "cpu_pressure", "value": "UNAVAILABLE"},
            {"key": "cpu_steal_ticks", "value": "0"},
        ])
        self.assertEqual(missing, ["cpu_pressure"])
        self.assertEqual(telemetry_missing_keys([]), ["telemetry_file_empty"])

    def test_result_archive_integrity_rejects_traversal_and_links(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            good = root / "good.tar.gz"
            with tarfile.open(good, "w:gz") as archive:
                info = tarfile.TarInfo("results/sample.txt")
                content = b"ok\n"
                info.size = len(content)
                archive.addfile(info, io.BytesIO(content))
            validate_result_archive(good)
            bad = root / "bad.tar.gz"
            with tarfile.open(bad, "w:gz") as archive:
                info = tarfile.TarInfo("../../outside.txt")
                content = b"unsafe"
                info.size = len(content)
                archive.addfile(info, io.BytesIO(content))
            with self.assertRaisesRegex(ValidationError, "unsafe archive member"):
                validate_result_archive(bad)
            duplicate = root / "duplicate.tar.gz"
            with tarfile.open(duplicate, "w:gz") as archive:
                for content in (b"first", b"second"):
                    info = tarfile.TarInfo("results/item.txt")
                    info.size = len(content)
                    archive.addfile(info, io.BytesIO(content))
            with self.assertRaisesRegex(ValidationError, "duplicate archive member"):
                validate_result_archive(duplicate)

    def test_result_archive_sidecar_and_inventory_are_checked_before_extraction(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            archive = root / "results.tar.gz"
            with tarfile.open(archive, "w:gz") as handle:
                info = tarfile.TarInfo("results/sample.txt")
                content = b"verified\n"
                info.size = len(content)
                handle.addfile(info, io.BytesIO(content))
            sidecar = archive.with_name(archive.name + ".sha256")
            sidecar.write_text(f"{sha256_file(archive)}  {archive.name}\n")
            self.assertEqual(verify_result_archive(archive), sha256_file(archive))
            archive.write_bytes(archive.read_bytes() + b"tampered")
            with self.assertRaisesRegex(ValidationError, "does not match"):
                verify_result_archive(archive)

    def test_finite_budget_rejects_extra_process_and_preserves_state(self) -> None:
        state = {}
        for _ in range(6):
            enforce_budget(state, "repeatability", successful=True, process_seconds=60)
        snapshot = dict(state)
        with self.assertRaisesRegex(ValidationError, "ceiling reached"):
            enforce_budget(state, "repeatability", successful=True, process_seconds=60)
        self.assertEqual(state, snapshot)
        with self.assertRaisesRegex(ValidationError, "120 minutes"):
            enforce_budget({"benchmark_process_minutes": 119}, "comparison", successful=True,
                           process_seconds=120)

    def test_invalid_replacements_are_finite(self) -> None:
        state = {}
        for _ in range(3):
            enforce_budget(state, "diagnostic", successful=False, process_seconds=1)
        with self.assertRaisesRegex(ValidationError, "replacement ceiling"):
            enforce_budget(state, "comparison", successful=False, process_seconds=1)

    def test_invalid_attempts_consume_the_cumulative_process_time_budget(self) -> None:
        state = {}
        enforce_budget(state, "comparison", successful=False, process_seconds=60)
        self.assertEqual(state["benchmark_process_minutes"], 1)
        self.assertEqual(state.get("comparison_processes", 0), 0)
        self.assertEqual(state["invalid_attempts"], 1)


if __name__ == "__main__":
    unittest.main()
