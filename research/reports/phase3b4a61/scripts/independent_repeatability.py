#!/usr/bin/env python3
"""Independent 6.1 line-L repeatability recomputation.

Deliberately does not import benchmark_protocol or any decision helper from the
main analyzer. It re-parses the raw headerless runtime-evidence.csv.gz rows with
the documented column order and re-implements the 5% relative-spread rule:

    spread = max(per-fork medians) / min(per-fork medians) - 1
    PASS iff spread <= 0.05

Usage: independent_repeatability.py <runs-root> <fork>... --json-out <path>
"""

from __future__ import annotations

import argparse
import csv
import gzip
import json
import math
import statistics
from pathlib import Path

# Documented headerless column order written by ResearchArtifactWriter consumers.
COLUMNS = [
    "case", "seed", "region", "mode", "status", "sample", "nanos", "allocated_bytes",
    "heap_used_bytes", "gc_count", "gc_time_ms", "rss_bytes", "sample_start_epoch_ms",
    "sample_end_epoch_ms", "jvm_uptime_start_ms", "jvm_uptime_end_ms", "thread_cpu_nanos",
    "process_cpu_nanos", "jit_compilation_ms_delta", "benchmark_pid", "fingerprint",
    "qualification_note",
]
MODES = ("uncached", "shared-contracts")
GATE_METRICS = {"wall_ms": "nanos", "thread_cpu_ms": "thread_cpu_nanos", "allocated_bytes": "allocated_bytes"}


def read_fork(path: Path) -> list[dict[str, str]]:
    """Read the headerless evidence rows.

    The harness writes the fingerprint component map unquoted, so a strict CSV
    reader yields more fields than the documented column list. The first 20
    columns precede the fingerprint and are unambiguous; the fingerprint is the
    comma-joined middle and the qualification note is the final field. The
    project parser (csv.DictReader with fixed fieldnames) silently truncates the
    fingerprint at its first comma instead; that data-quality difference is
    recorded in the 6.1 report.
    """
    rows = []
    with gzip.open(path, "rt", encoding="utf-8", newline="") as stream:
        for fields in csv.reader(stream):
            if not fields:
                continue
            if len(fields) < 22:
                raise SystemExit(f"unexpected column count {len(fields)} in {path}")
            row = dict(zip(COLUMNS[:20], fields[:20]))
            row["fingerprint"] = ",".join(fields[20:-1])
            row["qualification_note"] = fields[-1]
            if row["mode"] in MODES:
                rows.append(row)
    return rows


def medians(rows: list[dict[str, str]]) -> dict[tuple[str, str], dict[str, float]]:
    grouped: dict[tuple[str, str], dict[str, list[float]]] = {}
    for row in rows:
        bucket = grouped.setdefault((row["case"], row["mode"]), {name: [] for name in GATE_METRICS})
        for name, column in GATE_METRICS.items():
            bucket[name].append(float(row[column]) / (1e6 if column != "allocated_bytes" else 1.0))
    return {key: {name: statistics.median(values) for name, values in metrics.items()}
            for key, metrics in grouped.items()}


def stats(values: list[float]) -> dict[str, float]:
    mean = statistics.fmean(values)
    sd = statistics.stdev(values) if len(values) > 1 else 0.0
    return {
        "n": len(values), "min": min(values), "median": statistics.median(values), "max": max(values),
        "mean": mean, "sd": sd, "cv": (sd / mean) if mean else math.inf,
    }


def gate(process_medians: list[dict[tuple[str, str], dict[str, float]]], signal: float = 0.05):
    if len(process_medians) < 3:
        return False, [{"status": "INCOMPLETE", "successful_processes": len(process_medians)}]
    keys = set(process_medians[0])
    for process in process_medians[1:]:
        if set(process) != keys:
            return False, [{"status": "INCOMPLETE", "reason": "coverage differs"}]
    details = []
    all_ok = True
    for key in sorted(keys):
        for metric in GATE_METRICS:
            values = [process[key][metric] for process in process_medians]
            if min(values) > 0:
                spread = max(values) / min(values) - 1
            else:
                spread = math.inf
            ok = spread <= signal
            all_ok = all_ok and ok
            details.append({"case": key[0], "mode": key[1], "metric": metric,
                            "fork_medians": values, "relative_spread": spread,
                            "limit": signal, "status": "PASS" if ok else "FAIL",
                            "fork_stats": [stats([v]) for v in values]})
    return all_ok, details


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("runs_root", type=Path)
    parser.add_argument("forks", nargs="+")
    parser.add_argument("--json-out", type=Path)
    args = parser.parse_args()
    process_medians = []
    raw_rows = {}
    for fork in args.forks:
        rows = read_fork(args.runs_root / fork / "evidence/runtime-evidence.csv.gz")
        raw_rows[fork] = rows
        process_medians.append(medians(rows))
    ok, details = gate(process_medians)
    within = {}
    for fork, rows in raw_rows.items():
        grouped: dict[tuple[str, str], dict[str, list[float]]] = {}
        for row in rows:
            bucket = grouped.setdefault((row["case"], row["mode"]), {name: [] for name in GATE_METRICS})
            for name, column in GATE_METRICS.items():
                bucket[name].append(float(row[column]) / (1e6 if column != "allocated_bytes" else 1.0))
        within[fork] = {f"{case}|{mode}|{name}": stats(values)
                        for (case, mode), metrics in grouped.items()
                        for name, values in metrics.items()}
    result = {"gate": "PASS" if ok else "FAIL", "signal": 0.05,
              "decision": "PASS iff max(fork medians)/min(fork medians)-1 <= 0.05",
              "details": details, "within_fork": within}
    text = json.dumps(result, indent=2, sort_keys=True)
    if args.json_out:
        args.json_out.parent.mkdir(parents=True, exist_ok=True)
        args.json_out.write_text(text + "\n")
    print(text)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
