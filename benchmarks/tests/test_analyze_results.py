from __future__ import annotations

import csv
import gzip
import hashlib
import importlib.util
import json
from pathlib import Path
import sys
import tempfile
import unittest

SCRIPTS = Path(__file__).resolve().parents[1] / "scripts"
sys.path.insert(0, str(SCRIPTS))
spec = importlib.util.spec_from_file_location("analyze_results", SCRIPTS / "analyze-results.py")
analyze_results = importlib.util.module_from_spec(spec)
assert spec and spec.loader
spec.loader.exec_module(analyze_results)

from benchmark_protocol import FIELD_COMPONENTS, REVISIONS  # noqa: E402


class PerformanceVerdictTests(unittest.TestCase):
    def test_repeatability_failure_is_not_reported_as_host_failure(self) -> None:
        verdict = analyze_results.performance_verdict("PASS", "FAIL", "BLOCKED_REPEATABILITY", False)
        self.assertEqual(verdict, "PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY")

    def test_host_failure_keeps_precedence(self) -> None:
        verdict = analyze_results.performance_verdict("BLOCKED", "FAIL", "BLOCKED_HOST", False)
        self.assertEqual(verdict, "PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_HOST")


class AnalyzeRunValidationTests(unittest.TestCase):
    def make_valid_run(self, root: Path):
        release_id = "rpg-benchmark-phase3b4a41b3-20261210T120000Z-aaaaaaaaaaaa"
        harness_hash = "a" * 64
        generator_hash = "b" * 64
        release = root / "release"
        revision_dir = release / "revisions/C"
        revision_dir.mkdir(parents=True)
        identity = {
            "role": "C",
            "revision": REVISIONS["C"],
            "harness_sha256": harness_hash,
            "class_sha256": {
                "com.dungeonMaster.geography.RegionalTerrainGenerator": generator_hash,
                "com.dungeonMaster.geography.regionalstage.RegionalRoutingWorkspace": "c" * 64,
            },
        }
        (revision_dir / "revision.json").write_text(json.dumps(identity))
        (release / "manifest.json").write_text(json.dumps({
            "runtime": {"research_export_mode": "FULL", "research_export_budget_bytes": 67_108_864}
        }))

        run_dir = root / "run"
        run_dir.mkdir()
        manifest = {
            "run_id": "preflight-C-r1-p1-test",
            "phase": "repeatability",
            "revision_role": "C",
            "revision": REVISIONS["C"],
            "status": "PASS",
            "exit_code": 0,
            "release_id": release_id,
            "harness_sha256": harness_hash,
            "platform": "linux/amd64",
            "execution_mode": "direct-jvm",
            "protocol": {
                "cases": "qualified-lake-free",
                "isolated": False,
                "provider_observation": False,
                "samples_per_case_mode": 2,
                "warmups": 1,
                "stabilization_millis": 0,
                "jfr": False,
            },
            "research_export": {"mode": "FULL", "budget_bytes": 67_108_864, "requested_rows": 4},
        }
        (run_dir / "runtime-environment.properties").write_text(
            "measurement_schema=3\n"
            f"benchmark_revision={REVISIONS['C']}\n"
            f"harness_sha256={harness_hash}\n"
            "java.version=23.0.2\nos.arch=x86_64\navailable_processors=6\n"
            "max_heap_bytes=2147483648\nbenchmark_provider_observation=false\n"
            "benchmark_isolated=false\nbenchmark_warmups=1\nbenchmark_stabilization_millis=0\n"
            "jvm_input_arguments=-Xms512m -Xmx2g -XX:+UseG1GC -XX:ActiveProcessorCount=6 -Dterrain.research.export=FULL -Dterrain.research.fullBudgetBytes=67108864\n"
            f"regional_generator_class_sha256={generator_hash}\nrouting_workspace_class_sha256={'c' * 64}\n"
        )
        sample_fields = [
            "case", "seed", "region", "mode", "status", "sample", "nanos", "allocated_bytes",
            "heap_used_bytes", "gc_count", "gc_time_ms", "rss_bytes", "sample_start_epoch_ms",
            "sample_end_epoch_ms", "jvm_uptime_start_ms", "jvm_uptime_end_ms", "thread_cpu_nanos",
            "process_cpu_nanos", "jit_compilation_ms_delta", "benchmark_pid", "fingerprint", "qualification_note",
        ]
        field_rows = []
        with gzip.open(run_dir / "runtime-evidence.csv.gz", "wt", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(sample_fields)
            for mode in ("uncached", "shared-contracts"):
                for sample in range(2):
                    writer.writerow([
                        "qualified-lake-free", 24301, "10,19", mode, "PASS", sample, 1000, 2048,
                        1024, 0, 0, -1, 1, 2, 1, 2, 800, 900, 0, 11, "f" * 64, "",
                    ])
                    for component in FIELD_COMPONENTS:
                        digest = hashlib.sha256(component.encode()).hexdigest()
                        field_rows.append(["qualified-lake-free", 24301, "10,19", mode, sample, component, digest])
        with (run_dir / "field-hashes.csv").open("w", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(["case", "seed", "region", "mode", "sample", "component", "sha256"])
            writer.writerows(field_rows)

        stage_fields = ["case", "seed", "mode", "stage", "index", "wall_nanos", "thread_cpu_nanos",
                        "process_cpu_nanos", "allocated_bytes", "jit_compilation_ms_delta", "rss_bytes", "fingerprint"]
        stage_rows = [["", "", "", "jvm-initialization", 0, 1000, -1, -1, -1, -1, 100, ""]]
        for mode in ("uncached", "shared-contracts"):
            stage_rows.extend([
                ["qualified-lake-free", 24301, mode, "numerical-warmup", 0, 100, 80, 90, 300, 1, 100, ""],
                ["qualified-lake-free", 24301, mode, "fingerprint-warmup", 0, 100, 80, 90, 300, 1, 100, "f" * 64],
                ["qualified-lake-free", 24301, mode, "measurement-stabilization", 0, 100, -1, -1, -1, -1, 100, ""],
            ])
        with (run_dir / "protocol-stages.csv").open("w", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(stage_fields)
            writer.writerows(stage_rows)
        with (run_dir / "regional-generation-invocations.csv").open("w", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(["case", "mode", "regional_generator_invocations"])
            writer.writerows([["qualified-lake-free", mode, 3] for mode in ("uncached", "shared-contracts")])
        (run_dir / "research-export-summary.json").write_text(json.dumps({
            "mode": "FULL", "measurementsEvaluated": 4, "violationsObserved": 0,
            "recordsPersisted": 4, "recordsTruncated": 0, "exportComplete": True,
            "bytesWritten": 1024,
        }))
        (run_dir / "linux-telemetry.csv").write_text(
            "timestamp_epoch_ms,stage,source,key,value\n1,during,proc/pressure,cpu_pressure,UNAVAILABLE\n"
        )
        return release, release_id, run_dir, manifest

    def test_valid_pre_extraction_revision_run_keeps_missing_workspace_explicit(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            release, release_id, run_dir, manifest = self.make_valid_run(Path(temporary))
            rows, hashes, stages, invocations, errors = analyze_results.validate_run(
                run_dir, manifest, "linux/amd64", release_id, release
            )
            self.assertEqual(errors, [])
            self.assertEqual(len(rows), 4)
            self.assertEqual(len(hashes), 4 * len(FIELD_COMPONENTS))
            self.assertEqual(len(stages), 7)
            self.assertEqual(len(invocations), 2)

    def test_bad_invocation_count_invalidates_a_run(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            release, release_id, run_dir, manifest = self.make_valid_run(Path(temporary))
            path = run_dir / "regional-generation-invocations.csv"
            path.write_text(path.read_text().replace("qualified-lake-free,uncached,3", "qualified-lake-free,uncached,99"))
            _, _, _, _, errors = analyze_results.validate_run(
                run_dir, manifest, "linux/amd64", release_id, release
            )
            self.assertTrue(any("invocation counts differ" in error for error in errors))

    def test_truncated_full_evidence_export_invalidates_a_run(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            release, release_id, run_dir, manifest = self.make_valid_run(Path(temporary))
            export_path = run_dir / "research-export-summary.json"
            export = json.loads(export_path.read_text())
            export["recordsPersisted"] = 3
            export["recordsTruncated"] = 1
            export_path.write_text(json.dumps(export))
            _, _, _, _, errors = analyze_results.validate_run(
                run_dir, manifest, "linux/amd64", release_id, release
            )
            self.assertTrue(any("research export truncated" in error for error in errors))
            self.assertTrue(any("persisted row count" in error for error in errors))


if __name__ == "__main__":
    unittest.main()
