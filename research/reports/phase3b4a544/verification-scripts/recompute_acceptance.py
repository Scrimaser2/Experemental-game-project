#!/usr/bin/env python3
"""Recompute historical Q and A acceptance totals from the actual table rows.

Reads the immutable 5.4.3 matrix and crosswalk (never rewrites them) and emits a
machine-readable summary so that prose totals cannot drift from the rows.
"""
import json
import re
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]


def rows(path, prefix):
    text = path.read_text()
    found = re.findall(rf"^\| ({prefix}\d\d) \|.*?\| (PASS|PARTIAL|BLOCKED|FAIL|NOT_RUN|PASS \(Detekt\)) \|", text, re.M)
    return [(rid, status.replace(" (Detekt)", "")) for rid, status in found]


def main():
    q = rows(ROOT / "research/reports/phase3b4a543/acceptance-matrix.md", "Q")
    a = rows(ROOT / "research/reports/phase3b4a543/original-phase54-acceptance-crosswalk.md", "A")
    # The A crosswalk's status column is the third one (after historical); re-extract it.
    text = (ROOT / "research/reports/phase3b4a543/original-phase54-acceptance-crosswalk.md").read_text()
    a_current = re.findall(r"^\| (A\d\d) \| (PASS|PARTIAL|BLOCKED|FAIL|NOT_RUN) \| (PASS|PARTIAL|BLOCKED|FAIL|NOT_RUN) \|", text, re.M)
    summary = {
        "q_rows": len(q),
        "q_counts": dict(Counter(s for _, s in q)),
        "q_not_pass": [rid for rid, s in q if s != "PASS"],
        "q_prose_total_claimed": "11 PASS, 9 PARTIAL",
        "a_rows": len(a_current),
        "a_historical_counts": dict(Counter(h for _, h, _ in a_current)),
        "a_543_assessment_counts": dict(Counter(c for _, _, c in a_current)),
        "a_543_not_pass": [rid for rid, _, c in a_current if c != "PASS"],
    }
    out = ROOT / "research/reports/phase3b4a544/raw/historical-acceptance-recompute.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(summary, indent=2) + "\n")
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    sys.exit(main())
