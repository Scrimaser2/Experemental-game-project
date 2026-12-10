#!/usr/bin/env python3
"""Compare normalized Detekt finding identities for the retained phase baseline."""
from __future__ import annotations
import csv
import re
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PAIRS = {
    "core-full": (ROOT / "tests/detekt-baseline/core-full.xml", ROOT / "tests/detekt-current/core-full.xml"),
    "core-main": (ROOT / "tests/detekt-baseline/core-main.xml", ROOT / "tests/detekt-current/core-main.xml"),
    "lwjgl3": (ROOT / "tests/detekt-baseline/lwjgl3.xml", ROOT / "tests/detekt-current/lwjgl3.xml"),
    "rendering": (ROOT / "tests/detekt-baseline/rendering.xml", ROOT / "tests/detekt-current/rendering.xml"),
    "research": (ROOT / "tests/detekt-baseline/research.xml", ROOT / "tests/detekt-current/research.xml"),
}

def identities(path: Path) -> Counter:
    result = Counter()
    root = ET.parse(path).getroot()
    for file_node in root.findall(".//file"):
        file_name = file_node.attrib.get("name", "")
        for finding in file_node.findall("error"):
            message = finding.attrib.get("message", "")
            message = re.sub(r"(complexity:\s*)\d+", r"\1#", message)
            message = re.sub(r"(too long \()\d+(\))", r"\1#\2", message)
            result[(file_name, finding.attrib.get("source", ""), message)] += 1
    return result

def main() -> None:
    detail = ROOT / "tests/detekt-finding-identity-comparison.csv"
    summary = ROOT / "tests/detekt-finding-identity-summary.csv"
    detail_rows=[]; summary_rows=[]
    for module,(baseline_path,current_path) in PAIRS.items():
        before=identities(baseline_path); after=identities(current_path)
        shared=sum((before & after).values()); new=sum((after-before).values()); removed=sum((before-after).values())
        summary_rows.append([module,sum(before.values()),sum(after.values()),shared,new,removed])
        for identity in sorted(set(before)|set(after)):
            b=before[identity]; c=after[identity]
            status="SHARED" if b and c else "NEW" if c else "REMOVED"
            detail_rows.append([module,status,*identity,b,c])
    with detail.open("w",newline="") as handle:
        writer=csv.writer(handle); writer.writerow(["module","status","file","rule","normalized_message","baseline_count","current_count"]); writer.writerows(detail_rows)
    with summary.open("w",newline="") as handle:
        writer=csv.writer(handle); writer.writerow(["module","baseline_findings","current_findings","shared_identities","new_identities","removed_identities"]); writer.writerows(summary_rows)
    print("\n".join("%s: baseline=%d current=%d shared=%d new=%d removed=%d" % tuple(row) for row in summary_rows))
    if any(row[4] or row[5] for row in summary_rows): raise SystemExit(1)

if __name__ == "__main__": main()
