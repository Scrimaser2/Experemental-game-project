#!/usr/bin/env python3
"""Verify committed baseline/candidate fields and normalize bounded timing samples."""

import csv
import gzip
import json
import re
from statistics import median
from pathlib import Path


ROOT = Path(__file__).resolve().parent
RUNS = {
    "baseline": ROOT / "baseline-summary",
    "candidate": ROOT / "candidate-summary",
}
DIAGNOSTIC_RUNS = {
    "baseline": ROOT / "baseline-diagnostic",
    "candidate": ROOT / "candidate-diagnostic",
}


def load_field_hashes(path):
    with (path / "field-hashes.csv").open(newline="") as handle:
        rows = list(csv.DictReader(handle))
    return {
        (
            row["case"], row["seed"], row["region"], row["mode"],
            row["sample"], row["component"],
        ): row["sha256"]
        for row in rows
    }


def load_summary(path):
    with (path / "benchmark-summary.csv").open(newline="") as handle:
        return list(csv.DictReader(handle))


def load_raw_samples(path, revision):
    rows = []
    with gzip.open(path / "runtime-evidence.csv.gz", "rt", newline="") as handle:
        for raw in handle:
            # The legacy writer emitted its data-class fingerprint without CSV quoting.
            # Timing and allocation columns precede that field and remain unambiguous.
            prefix = next(csv.reader([raw]))
            if len(prefix) < 12:
                continue
            match = re.search(r"RegionalStateFingerprint\(sha256=([0-9a-f]{64})", raw)
            rows.append({
                "revision": revision,
                "case": prefix[0],
                "seed": prefix[1],
                "region": prefix[2].strip('"'),
                "mode": prefix[3],
                "status": prefix[4],
                "sample": prefix[5],
                "elapsed_ns": prefix[6],
                "allocated_bytes": prefix[7],
                "heap_used_bytes": prefix[8],
                "gc_count": prefix[9],
                "gc_time_ms": prefix[10],
                "rss_bytes": prefix[11],
                "fingerprint_sha256": match.group(1) if match else "",
            })
    return rows


baseline_hashes = load_field_hashes(RUNS["baseline"])
candidate_hashes = load_field_hashes(RUNS["candidate"])
baseline_summary = load_summary(RUNS["baseline"])
candidate_summary = load_summary(RUNS["candidate"])
hash_differences = [
    key for key in baseline_hashes.keys() | candidate_hashes.keys()
    if baseline_hashes.get(key) != candidate_hashes.get(key)
]
if baseline_hashes.keys() != candidate_hashes.keys():
    raise SystemExit("Baseline/candidate characterization keys differ")
if hash_differences:
    raise SystemExit(f"Found {len(hash_differences)} component hash differences")

raw_rows = []
for revision, path in DIAGNOSTIC_RUNS.items():
    rows = load_raw_samples(path, revision)
    if len(rows) != 55:
        raise SystemExit(f"Expected 55 persisted selected rows for {revision}; got {len(rows)}")
    raw_rows.extend(rows)

samples_path = ROOT / "raw-samples.csv"
with samples_path.open("w", newline="") as handle:
    columns = list(raw_rows[0])
    writer = csv.DictWriter(handle, fieldnames=columns, lineterminator="\n")
    writer.writeheader()
    writer.writerows(raw_rows)

summary = {
    "baseline_commit": "1cda2f3",
    "candidate_commit": "225387939ac40d6a95321e5d8b4088a786a26f89",
    "field_hash_keys_per_revision": len(baseline_hashes),
    "field_hash_differences": len(hash_differences),
    "diagnostic_rows_per_revision": 55,
    "diagnostic_rows_combined": len(raw_rows),
    "statuses": {
        revision: sorted({row["status"] for row in rows})
        for revision, rows in (("baseline", baseline_summary), ("candidate", candidate_summary))
    },
}
(ROOT / "differential-summary.json").write_text(json.dumps(summary, indent=2) + "\n")

def group_summary(rows):
    return {(row["case"], row["mode"]): row for row in rows}


first_baseline = group_summary(baseline_summary)
first_candidate = group_summary(candidate_summary)
raw_groups = {}
for row in raw_rows:
    raw_groups.setdefault((row["revision"], row["case"], row["mode"]), []).append(row)

performance_rows = []
for case, mode in sorted(set((r["case"], r["mode"]) for r in raw_rows)):
    base_summary = first_baseline.get((case, mode))
    cand_summary = first_candidate.get((case, mode))
    if not base_summary or not cand_summary:
        continue
    b_rows = raw_groups[("baseline", case, mode)]
    c_rows = raw_groups[("candidate", case, mode)]
    b_times = [int(row["elapsed_ns"]) / 1e6 for row in b_rows]
    c_times = [int(row["elapsed_ns"]) / 1e6 for row in c_rows]
    b_alloc = [int(row["allocated_bytes"]) for row in b_rows]
    c_alloc = [int(row["allocated_bytes"]) for row in c_rows]
    first_base_time = float(base_summary["median_ms"])
    first_cand_time = float(cand_summary["median_ms"])
    first_base_alloc = int(base_summary["median_allocated_bytes"])
    first_cand_alloc = int(cand_summary["median_allocated_bytes"])
    second_base_time = median(b_times)
    second_cand_time = median(c_times)
    second_base_alloc = int(median(b_alloc))
    second_cand_alloc = int(median(c_alloc))
    performance_rows.append({
        "case": case,
        "mode": mode,
        "summary_baseline_median_ms": f"{first_base_time:.3f}",
        "summary_candidate_median_ms": f"{first_cand_time:.3f}",
        "summary_time_delta_percent": f"{(first_cand_time / first_base_time - 1) * 100:.1f}",
        "summary_baseline_median_alloc_bytes": first_base_alloc,
        "summary_candidate_median_alloc_bytes": first_cand_alloc,
        "summary_alloc_delta_percent": f"{(first_cand_alloc / first_base_alloc - 1) * 100:.1f}",
        "diagnostic_baseline_median_ms": f"{second_base_time:.3f}",
        "diagnostic_candidate_median_ms": f"{second_cand_time:.3f}",
        "diagnostic_time_delta_percent": f"{(second_cand_time / second_base_time - 1) * 100:.1f}",
        "diagnostic_baseline_min_ms": f"{min(b_times):.3f}",
        "diagnostic_baseline_max_ms": f"{max(b_times):.3f}",
        "diagnostic_candidate_min_ms": f"{min(c_times):.3f}",
        "diagnostic_candidate_max_ms": f"{max(c_times):.3f}",
        "diagnostic_baseline_median_alloc_bytes": second_base_alloc,
        "diagnostic_candidate_median_alloc_bytes": second_cand_alloc,
        "diagnostic_alloc_delta_percent": f"{(second_cand_alloc / second_base_alloc - 1) * 100:.1f}",
    })

with (ROOT / "performance-deltas.csv").open("w", newline="") as handle:
    writer = csv.DictWriter(handle, fieldnames=list(performance_rows[0]), lineterminator="\n")
    writer.writeheader()
    writer.writerows(performance_rows)
print(json.dumps(summary, indent=2))
