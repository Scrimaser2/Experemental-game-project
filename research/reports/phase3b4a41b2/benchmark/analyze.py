#!/usr/bin/env python3
"""Rebuild process summaries and matched ratios from retained native sample files."""

from __future__ import annotations

import csv
import gzip
import json
import random
import statistics
from pathlib import Path


FIELDS = [
    "case", "seed", "region", "mode", "status", "sample", "nanos", "allocated_bytes",
    "heap_used_bytes", "gc_count", "gc_time_ms", "rss_bytes", "sample_start_epoch_ms",
    "sample_end_epoch_ms", "jvm_uptime_start_ms", "jvm_uptime_end_ms", "thread_cpu_nanos",
    "process_cpu_nanos", "jit_compilation_ms_delta", "benchmark_pid", "fingerprint",
    "qualification_note",
]
NUMERIC = ["sample", "nanos", "allocated_bytes", "heap_used_bytes", "gc_count", "gc_time_ms", "rss_bytes",
           "sample_start_epoch_ms", "sample_end_epoch_ms", "jvm_uptime_start_ms", "jvm_uptime_end_ms",
           "thread_cpu_nanos", "process_cpu_nanos", "jit_compilation_ms_delta", "benchmark_pid"]
METRICS = {
    "wall_ms": lambda row: int(row["nanos"]) / 1e6,
    "thread_cpu_ms": lambda row: int(row["thread_cpu_nanos"]) / 1e6,
    "process_cpu_ms": lambda row: int(row["process_cpu_nanos"]) / 1e6,
    "allocated_bytes": lambda row: int(row["allocated_bytes"]),
}
MODES = {"uncached", "shared-contracts"}


def quantile(values: list[float], fraction: float) -> float:
    ordered = sorted(values)
    if len(ordered) == 1:
        return ordered[0]
    position = (len(ordered) - 1) * fraction
    lower = int(position)
    upper = min(lower + 1, len(ordered) - 1)
    weight = position - lower
    return ordered[lower] * (1 - weight) + ordered[upper] * weight


def bootstrap_median_interval(values: list[float], seed: int = 0x341B2, draws: int = 20_000) -> tuple[float, float]:
    generator = random.Random(seed)
    samples = [statistics.median(generator.choices(values, k=len(values))) for _ in range(draws)]
    return quantile(samples, 0.025), quantile(samples, 0.975)


def load_run(run_dir: Path) -> tuple[dict, list[dict], list[dict]]:
    manifest = json.loads((run_dir / "run-manifest.json").read_text())
    if manifest.get("status") != "PASS_RUNTIME_AND_SAMPLE_VALIDATION":
        raise RuntimeError(f"unvalidated benchmark run: {run_dir} ({manifest.get('status')})")
    with gzip.open(run_dir / "runtime-evidence.csv.gz", "rt", newline="") as handle:
        rows = list(csv.DictReader(handle, fieldnames=FIELDS))
    rows = [row for row in rows if row["mode"] in MODES]
    for row in rows:
        for field in NUMERIC:
            row[field] = int(row[field])
    events = list(csv.DictReader((run_dir / "gc-notifications.csv").open()))
    for event in events:
        for key in ("gc_id", "start_jvm_uptime_ms", "duration_ms"):
            event[key] = int(event[key])
    for row in rows:
        start = row["jvm_uptime_start_ms"]
        end = row["jvm_uptime_end_ms"]
        overlaps = []
        for event in events:
            event_start = event["start_jvm_uptime_ms"]
            event_end = event_start + event["duration_ms"]
            overlap = max(0, min(end, event_end) - max(start, event_start))
            if overlap:
                overlaps.append((event, overlap))
        row["gc_event_count"] = len(overlaps)
        row["gc_event_overlap_ms"] = sum(overlap for _, overlap in overlaps)
        row["run_id"] = manifest["run_id"]
        row["revision"] = manifest["revision"]
        row["role"] = manifest["role"]
        if manifest["run_id"].startswith("priority-block-"):
            row["phase"] = "priority"
            row["block"] = manifest["run_id"].split("-")[2]
        elif manifest["run_id"].startswith("full-block-"):
            row["phase"] = "full"
            row["block"] = manifest["run_id"].split("-")[2]
        else:
            row["phase"] = ""
            row["block"] = ""
    return manifest, rows, events


def summarize(values: list[float]) -> dict[str, float]:
    median = statistics.median(values)
    return {
        "n": len(values),
        "median": median,
        "mad": statistics.median(abs(value - median) for value in values),
        "q1": quantile(values, 0.25),
        "q3": quantile(values, 0.75),
        "min": min(values),
        "max": max(values),
    }


def write_csv(path: Path, header: list[str], rows: list[list]) -> None:
    with path.open("w", newline="") as handle:
        writer = csv.writer(handle)
        writer.writerow(header)
        writer.writerows(rows)


def main() -> None:
    script = Path(__file__).resolve()
    report_dir = script.parents[1]
    perf_dir = report_dir / "performance"
    run_dirs = [path for path in perf_dir.iterdir() if path.is_dir() and (path / "runtime-evidence.csv.gz").exists()]
    run_dirs.sort(key=lambda path: path.name)
    all_rows = []
    run_manifests = []
    process_groups = {}
    field_hashes_by_run = {}
    for run_dir in run_dirs:
        manifest, rows, _ = load_run(run_dir)
        run_manifests.append(manifest)
        for row in rows:
            all_rows.append(row)
            process_groups.setdefault((manifest["run_id"], row["case"], row["mode"]), []).append(row)
        with (run_dir / "field-hashes.csv").open(newline="") as handle:
            hashes = {}
            for row in csv.DictReader(handle):
                key = (row["case"], row["seed"], row["region"], row["mode"], int(row["sample"]), row["component"])
                if key in hashes:
                    raise RuntimeError(f"duplicate field hash for {manifest['run_id']}: {key}")
                hashes[key] = row["sha256"]
        field_hashes_by_run[manifest["run_id"]] = hashes

    raw_header = ["run_id", "role", "phase", "block", "revision", *FIELDS, "gc_event_count", "gc_event_overlap_ms"]
    raw_rows = []
    for row in all_rows:
        raw_rows.append([row["run_id"], row["role"], row["phase"], row["block"], row["revision"], *[row[field] for field in FIELDS],
                         row["gc_event_count"], row["gc_event_overlap_ms"]])
    write_csv(perf_dir / "native-raw-samples.csv", raw_header, raw_rows)

    process_header = ["run_id", "role", "phase", "block", "revision", "case", "mode", "metric", "n", "median", "mad", "q1", "q3", "min", "max"]
    process_rows = []
    for (run_id, case, mode), samples in sorted(process_groups.items()):
        first = samples[0]
        for metric, getter in METRICS.items():
            stats = summarize([getter(row) for row in samples])
            process_rows.append([run_id, first["role"], first["phase"], first["block"], first["revision"], case, mode, metric,
                                 stats["n"], stats["median"], stats["mad"], stats["q1"], stats["q3"], stats["min"], stats["max"]])
    write_csv(perf_dir / "native-process-summary.csv", process_header, process_rows)

    comparison_rows = []
    matched_blocks = sorted({(row["phase"], row["block"]) for row in all_rows if row["phase"] and row["block"]})
    for phase, block in matched_blocks:
        for case in sorted({row["case"] for row in all_rows if row["phase"] == phase and row["block"] == block}):
            for mode in sorted(MODES):
                groups = {}
                for revision in "ABC":
                    run_id = f"{phase}-block-{int(block):02d}-{revision}"
                    samples = process_groups.get((run_id, case, mode))
                    if samples:
                        groups[revision] = samples
                if set(groups) != set("ABC"):
                    continue
                for metric, getter in METRICS.items():
                    med = {revision: statistics.median(getter(row) for row in rows) for revision, rows in groups.items()}
                    comparison_rows.append([phase, block, case, mode, metric, med["A"], med["B"], med["C"],
                                            med["B"] / med["A"], med["C"] / med["B"], med["C"] / med["A"]])
    comparison_header = ["phase", "block", "case", "mode", "metric", "A_median", "B_median", "C_median", "B_over_A", "C_over_B", "C_over_A"]
    write_csv(perf_dir / "native-block-comparison.csv", comparison_header, comparison_rows)

    field_hash_rows = []
    for phase, block in matched_blocks:
        for case in sorted({row["case"] for row in all_rows if row["phase"] == phase and row["block"] == block}):
            for mode in sorted(MODES):
                run_ids = {revision: f"{phase}-block-{int(block):02d}-{revision}" for revision in "ABC"}
                if any(run_id not in field_hashes_by_run for run_id in run_ids.values()):
                    continue
                hashes_by_revision = {revision: field_hashes_by_run[run_id] for revision, run_id in run_ids.items()}
                all_keys = set().union(*(hashes.keys() for hashes in hashes_by_revision.values()))
                selected_keys = sorted(key for key in all_keys if key[0] == case and key[3] == mode)
                for key in selected_keys:
                    values = {revision: hashes.get(key, "") for revision, hashes in hashes_by_revision.items()}
                    field_hash_rows.append([phase, block, *key[:5], key[5], values["A"], values["B"], values["C"],
                                            str(bool(values["A"] and values["A"] == values["B"] == values["C"])).lower()])
    field_hash_header = ["phase", "block", "case", "seed", "region", "mode", "sample", "component", "A_sha256", "B_sha256", "C_sha256", "equal"]
    write_csv(perf_dir / "native-field-hash-comparison.csv", field_hash_header, field_hash_rows)

    grouped_ratios = {}
    for row in comparison_rows:
        grouped_ratios.setdefault((row[0], row[2], row[3], row[4]), []).append(
            {"B_over_A": row[8], "C_over_B": row[9], "C_over_A": row[10]}
        )
    summary_rows = []
    for (phase, case, mode, metric), rows in sorted(grouped_ratios.items()):
        for ratio_name in ("B_over_A", "C_over_B", "C_over_A"):
            values = [float(row[ratio_name]) for row in rows]
            low, high = bootstrap_median_interval(values)
            stats = summarize(values)
            summary_rows.append([phase, case, mode, metric, ratio_name, stats["n"], stats["median"], low, high,
                                 stats["min"], stats["max"], ";".join(f"{v:.6f}" for v in values)])
    summary_header = ["phase", "case", "mode", "metric", "ratio", "matched_blocks", "median_ratio", "bootstrap_95_low", "bootstrap_95_high", "min", "max", "block_ratios"]
    write_csv(perf_dir / "native-comparison-summary.csv", summary_header, summary_rows)

    anomalies = []
    for (run_id, case, mode), samples in sorted(process_groups.items()):
        walls = [int(row["nanos"]) / 1e6 for row in samples]
        median = statistics.median(walls)
        for row, wall in zip(samples, walls):
            thread = int(row["thread_cpu_nanos"]) / 1e6
            if wall >= median * 1.5 or (thread >= 0 and wall - thread >= 20 and wall / max(thread, 1e-9) >= 1.15):
                anomalies.append([run_id, case, mode, row["sample"], wall, thread, wall / max(thread, 1e-9),
                                  int(row["process_cpu_nanos"]) / 1e6, row["allocated_bytes"], row["gc_count"],
                                  row["gc_time_ms"], row["jit_compilation_ms_delta"], row["gc_event_count"],
                                  row["gc_event_overlap_ms"], row["sample_start_epoch_ms"], row["jvm_uptime_start_ms"]])
    anomaly_header = ["run_id", "case", "mode", "sample", "wall_ms", "thread_cpu_ms", "wall_over_thread_cpu",
                      "process_cpu_ms", "allocated_bytes", "gc_count_delta", "gc_time_ms_delta", "jit_compilation_ms_delta",
                      "gc_event_count", "gc_event_overlap_ms", "sample_start_epoch_ms", "jvm_uptime_start_ms"]
    write_csv(perf_dir / "native-anomalies.csv", anomaly_header, anomalies)

    repeat_rows = []
    repeat_manifests = [manifest for manifest in run_manifests if manifest["role"] == "native C repeatability, pipeline 3, schema 2, 10 warmups"]
    repeat_ids = [manifest["run_id"] for manifest in repeat_manifests]
    repeat_cases = {row["case"] for row in all_rows if row["run_id"] in repeat_ids}
    for case in sorted(repeat_cases):
        for mode in sorted(MODES):
            for metric, getter in METRICS.items():
                values = []
                for run_id in repeat_ids:
                    samples = process_groups.get((run_id, case, mode), [])
                    if samples:
                        values.append(statistics.median(getter(row) for row in samples))
                if values:
                    stats = summarize(values)
                    repeat_rows.append([case, mode, metric, len(values), stats["median"], stats["min"], stats["max"],
                                        stats["max"] / stats["min"], stats["mad"], stats["q1"], stats["q3"]])
    repeat_header = ["case", "mode", "metric", "processes", "median_of_process_medians", "min_process_median",
                     "max_process_median", "max_over_min", "between_process_mad", "q1", "q3"]
    write_csv(perf_dir / "native-repeatability-summary.csv", repeat_header, repeat_rows)
    print(f"Analyzed {len(run_manifests)} processes, {len(all_rows)} generation samples, {len(comparison_rows)} matched rows.")


if __name__ == "__main__":
    main()
