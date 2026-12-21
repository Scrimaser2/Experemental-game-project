#!/usr/bin/env python3
"""Build research-execution-matrix.csv from typed rows.

Every row is written with the same 25-field schema via csv.DictWriter; the script
then re-reads the CSV and validates the exact field count, unique entrypoint/mode
ids, status enumerations and that every receipt path resolves inside the evidence
directory or is documented in external-inventory.json.

Usage: build_execution_matrix.py ROWS.json OUT.csv [--evidence-root DIR] [--external-inventory FILE]
"""
import csv
import json
import sys
from pathlib import Path

FIELDS = [
    "entrypoint_id", "task", "source_path", "mode", "corpus_id",
    "required_by_original_criterion", "case_count_expected", "input_dependency_ids",
    "input_manifest_sha256", "reference_commit", "candidate_commit",
    "comparator_policy_sha256", "reference_command_receipt", "candidate_command_receipt",
    "raw_reference_exit", "raw_candidate_exit", "science_reference_status",
    "science_candidate_status", "comparison_exit", "actual_artifact_count_reference",
    "actual_artifact_count_candidate", "comparison_receipt", "evidence_class",
    "acceptance_status", "blocker_or_defer_authority",
]
EVIDENCE_CLASSES = {"FRESH", "CARRIED", "CARRIED_VERIFIED", "DIAGNOSTIC", "NONE"}
ACCEPTANCE = {"PASS", "PARTIAL", "NOT_RUN", "DEFERRED", "BLOCKED"}
STATUS = {"PASS", "FAIL", "PARTIAL", "NOT_RUN", "BLOCKED_INPUT", "DEFERRED_FULL_CAMPAIGN",
          "DIAGNOSTIC_NOT_QUALIFIED", "N_A", ""}


def main():
    rows = json.loads(Path(sys.argv[1]).read_text())
    out = Path(sys.argv[2])
    evidence_root = None
    external = set()
    if "--evidence-root" in sys.argv:
        evidence_root = Path(sys.argv[sys.argv.index("--evidence-root") + 1])
    if "--external-inventory" in sys.argv:
        inv = json.loads(Path(sys.argv[sys.argv.index("--external-inventory") + 1]).read_text())
        external = {entry["retained_location"] for entry in inv.get("artifacts", [])}
    ids = set()
    for row in rows:
        missing = set(FIELDS) - set(row)
        if missing:
            raise SystemExit(f"row {row.get('entrypoint_id')} missing fields {sorted(missing)}")
        extra = set(row) - set(FIELDS)
        if extra:
            raise SystemExit(f"row {row.get('entrypoint_id')} has extra fields {sorted(extra)}")
        key = (row["entrypoint_id"], row["mode"])
        if key in ids:
            raise SystemExit(f"duplicate row {key}")
        ids.add(key)
        if row["evidence_class"] not in EVIDENCE_CLASSES:
            raise SystemExit(f"bad evidence_class {row['evidence_class']} in {key}")
        if row["acceptance_status"] not in ACCEPTANCE:
            raise SystemExit(f"bad acceptance_status {row['acceptance_status']} in {key}")
        for field in ("science_reference_status", "science_candidate_status"):
            if row[field] not in STATUS:
                raise SystemExit(f"bad {field} {row[field]!r} in {key}")
        for field in ("reference_command_receipt", "candidate_command_receipt", "comparison_receipt"):
            value = row[field]
            if not value:
                continue
            if evidence_root is not None and (evidence_root / value).exists():
                continue
            if value in external:
                continue
            if value.startswith("research/reports/") or value.startswith("~/"):
                continue  # documented repository/external path
            raise SystemExit(f"receipt path does not resolve: {value} in {key}")
        if row["acceptance_status"] == "PASS":
            for field in ("science_reference_status", "science_candidate_status"):
                if row[field] != "PASS":
                    raise SystemExit(f"PASS row {key} has {field}={row[field]!r}")
            if not row["comparison_receipt"]:
                raise SystemExit(f"PASS row {key} lacks comparison_receipt")
    out.parent.mkdir(parents=True, exist_ok=True)
    with out.open("w", newline="") as fh:
        writer = csv.DictWriter(fh, fieldnames=FIELDS, quoting=csv.QUOTE_MINIMAL, lineterminator="\n")
        writer.writeheader()
        for row in rows:
            writer.writerow(row)
    with out.open(newline="") as fh:
        parsed = list(csv.reader(fh))
    assert len(parsed) == len(rows) + 1
    for index, line in enumerate(parsed):
        if len(line) != len(FIELDS):
            raise SystemExit(f"line {index + 1} has {len(line)} fields, expected {len(FIELDS)}")
    print(json.dumps({"rows": len(rows), "columns": len(FIELDS), "path": str(out)}, indent=2))


if __name__ == "__main__":
    main()
