#!/usr/bin/env python3
"""Complete the 185-record Detekt finding ledger by multiset reconciliation.

Matches current Detekt XML findings to original ledger rows by
(file basename, rule, message) multiplicity. Rows present in the current XML
are OPEN; the rest are RESOLVED (static-analysis identity only - scientific
qualification is tracked separately and never implied by this script).

Usage:
  generate_finding_ledger.py --ledger phase3b4a54/finding-ledger.csv \
      --xml current-detektResearch.xml [--xml more.xml ...] \
      --resolved-commit <sha-for-static-resolution> --out finding-ledger.csv
"""
import argparse
import csv
import sys
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
from pathlib import Path


def xml_findings(path):
    findings = []
    for file_el in ET.parse(path).getroot().iter("file"):
        name = Path(file_el.get("name", "")).name
        for err in file_el.iter("error"):
            rule = err.get("source", "").removeprefix("detekt.")
            findings.append((name, rule, (err.get("message") or "").strip()))
    return findings


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--ledger", required=True)
    parser.add_argument("--xml", action="append", required=True)
    parser.add_argument("--resolved-commit", required=True)
    parser.add_argument("--checkpoint-terrainresearch", default="D (phase3b4a541)")
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    with open(args.ledger, newline="", encoding="utf-8") as fh:
        rows = list(csv.DictReader(fh))
        fieldnames = list(rows[0].keys()) if rows else []

    current = []
    for xml in args.xml:
        current.extend(xml_findings(xml))
    current_counter = Counter(current)

    # Queue of ledger row indexes per identity, consumed in ledger order.
    queues = defaultdict(list)
    for idx, row in enumerate(rows):
        key = (Path(row["scope_file"]).name, row["rule"], row["original_message"].strip())
        queues[key].append(idx)

    open_indexes = set()
    unmatched_current = []
    consumed = Counter()
    for key in current:
        queue = queues.get(key, [])
        pos = consumed[key]
        if pos < len(queue):
            open_indexes.add(queue[pos])
            consumed[key] += 1
        else:
            unmatched_current.append(key)
    if unmatched_current:
        print(f"ERROR: {len(unmatched_current)} current findings have no ledger identity:", file=sys.stderr)
        for key in unmatched_current:
            print(f"  {key}", file=sys.stderr)
        return 2

    extra_columns = ["status", "resolution_checkpoint", "resolution_commit", "scientific_qualification", "current_match_count"]
    header = fieldnames + [c for c in extra_columns if c not in fieldnames]
    terrain_file = "TerrainResearch.kt"
    with open(args.out, "w", newline="", encoding="utf-8") as fh:
        writer = csv.DictWriter(fh, fieldnames=header)
        writer.writeheader()
        for idx, row in enumerate(rows):
            out = {k: row.get(k, "") for k in fieldnames}
            is_open = idx in open_indexes
            is_terrain = Path(row["scope_file"]).name == terrain_file
            if is_open:
                out["status"] = "OPEN_DEFERRED_REPLAY" if not is_terrain else "OPEN"
                out["resolution_checkpoint"] = ""
                out["resolution_commit"] = ""
            else:
                out["status"] = "RESOLVED_STATIC"
                out["resolution_checkpoint"] = args.checkpoint_terrainresearch if is_terrain else "551c6b73a373e7601d4db76140ba4af946c44fca (5.4 partial)"
                out["resolution_commit"] = args.resolved_commit if is_terrain else "551c6b73a373e7601d4db76140ba4af946c44fca"
            out["scientific_qualification"] = "SEPARATE"
            out["current_match_count"] = "1" if is_open else "0"
            writer.writerow(out)

    resolved = len(rows) - len(open_indexes)
    print(f"ledger rows={len(rows)} resolved_static={resolved} open={len(open_indexes)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
