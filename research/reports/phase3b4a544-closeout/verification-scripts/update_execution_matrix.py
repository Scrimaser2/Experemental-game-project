#!/usr/bin/env python3
"""Update the 31x25 research execution matrix with actual closeout receipts.

Reads the immutable 5.4.4 matrix and writes the closeout matrix. Every changed
cell is listed explicitly; the schema and all untouched rows are preserved and
the output is validated as 25 fields per row.
"""
import csv
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]
OLD = ROOT / "research/reports/phase3b4a544/research-execution-matrix.csv"
NEW = ROOT / "research/reports/phase3b4a544-closeout/research-execution-matrix.csv"
E = "research/reports/phase3b4a544-closeout"
CAND = "ab7f2878fd8e444af5d5cd47a959b20c7770a330"
REF = "1790b300858d51d7b436705a968cd926c2b4e78c"
GENERIC_POLICY = "df86c62ca5273619cab0b76f4c0941afe02666ec9657ac0fdfb06e59d4d442ee"
TERRAIN_POLICY = "e190d9f0f105c5d61c8a8c64bd319a889d5fc2a2d9c779e4f0cbb028e7581e54"

# task + mode prefix -> explicit column updates
UPDATES = [
    ("terrainResearch", "source default", {
        9: REF, 10: CAND, 11: TERRAIN_POLICY,
        12: f"{E}/raw/logs/c3-ref.log", 13: f"{E}/raw/logs/c3-cand3.log",
        14: "0", 15: "0", 16: "PASS", 17: "PASS", 18: "0",
        19: "50", 20: "50",
        21: f"{E}/campaign-receipts/terrain-research-default-png-on.scope-receipt.json",
        22: "FRESH", 23: "PASS", 24: "",
    }),
    ("terrainHierarchyPhase3A2", "lake regions ON", {
        9: REF, 10: CAND, 11: GENERIC_POLICY,
        12: f"{E}/raw/logs/c1-ref2.log", 13: f"{E}/raw/logs/c1-cand2.log",
        14: "0", 15: "0", 16: "PASS", 17: "PASS", 18: "0",
        19: "162", 20: "162",
        21: f"{E}/campaign-receipts/hierarchy-lake-region-on.scope-receipt.json",
        22: "FRESH", 23: "PASS", 24: "",
    }),
    ("terrainRegionalPartitionQualification", "all 20 seeds", {
        9: REF, 10: CAND, 11: GENERIC_POLICY,
        12: f"{E}/raw/logs/c2-ref.log", 13: f"{E}/raw/logs/c2-cand2.log",
        14: "0", 15: "0", 16: "PASS", 17: "PASS", 18: "0",
        19: "12", 20: "12",
        21: f"{E}/campaign-receipts/regional-partition-qualification.scope-receipt.json",
        22: "FRESH", 23: "PASS", 24: "",
    }),
    ("terrainFlowResearch", "source full", {
        9: REF, 10: CAND, 11: GENERIC_POLICY, 23: "BLOCKED",
        24: ("BLOCKED: 200-seed baseline-v6 compatibility input missing (only seeds 24301,285101 retained; "
             "5.4.3 regeneration was header-only); pilot seed 24301 repeats=1 measured 64.91 s / 2.6 MB, "
             "projected ~10-14 h per side; exact continuation "
             "`./gradlew :core:terrainFlowResearch -PresearchArgs=\"--full --out=<task-owned>\"`; "
             "no resolution/seed/repeat reduction"),
    }),
    ("terrainHierarchyPhase3A2bReplay", "full 14-case", {
        21: f"{E}/campaign-receipts/replay-full.scope-receipt.json",
        22: "CARRIED_VERIFIED", 23: "PASS",
        24: "trees carried from c1dba86; strict external plan FULL_CAMPAIGN_QUALIFIED (14/14 cases, admission PASS)",
    }),
    ("terrainHierarchyPhase3A2bReplay", "gzip pair", {
        21: f"{E}/campaign-receipts/replay-gzip.scope-receipt.json",
        22: "CARRIED_VERIFIED", 23: "PASS",
        24: "trees carried from c1dba86; strict external plan FULL_CAMPAIGN_QUALIFIED (1/1 case, admission PASS)",
    }),
    ("LegacyCrossRevision", "3 seeds Legacy", {
        12: f"{E}/raw/logs/legacy-ref-run2.log", 13: f"{E}/raw/logs/legacy-cand-run.log",
        14: "0", 15: "0", 16: "PASS", 17: "PASS", 18: "0",
        19: "3", 20: "3", 21: f"{E}/raw/legacy/legacy-fresh-hashes.txt",
        22: "FRESH", 23: "PASS",
        24: "fresh two-side harness run; triple compare byte-identical aadaa5d1... with the historical payload",
    }),
]


def main():
    with OLD.open(newline="") as handle:
        rows = list(csv.reader(handle))
    header, data = rows[0], rows[1:]
    if len(header) != 25:
        raise SystemExit(f"old matrix header has {len(header)} fields, expected 25")
    applied = set()
    for row in data:
        if len(row) != 25:
            raise SystemExit(f"old matrix row has {len(row)} fields: {row[0]}")
        for index, (task, prefix, updates) in enumerate(UPDATES):
            if row[0] == task and row[3].startswith(prefix):
                for column, value in updates.items():
                    row[column] = value
                applied.add(index)
    missing = [UPDATES[i][:2] for i in range(len(UPDATES)) if i not in applied]
    if missing:
        raise SystemExit(f"no matrix row matched: {missing}")
    NEW.parent.mkdir(parents=True, exist_ok=True)
    with NEW.open("w", newline="") as handle:
        writer = csv.writer(handle, lineterminator="\n")
        writer.writerow(header)
        writer.writerows(data)
    with NEW.open(newline="") as handle:
        check = list(csv.reader(handle))
    if len(check) != 32 or any(len(row) != 25 for row in check):
        raise SystemExit("new matrix is not 31 data rows x 25 fields")
    statuses = {}
    for row in check[1:]:
        statuses[row[23]] = statuses.get(row[23], 0) + 1
    print(f"wrote {NEW} rows={len(check) - 1} fields=25 statuses={statuses}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
