#!/usr/bin/env python3
"""Render acceptance-matrix.md from acceptance-matrix.json (single source).

Each row: id, condition, status (PASS/PARTIAL/BLOCKED/FAIL), observation,
evidence_path, evidence_location. Optional rows (not run) are kept in a separate
NOT_RUN registry inside the JSON and are rendered as a separate table.
"""

from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def main() -> int:
    data = json.loads((ROOT / 'acceptance-matrix.json').read_text())
    lines = [
        '# Acceptance matrix - Phase 3B.4a.6.1',
        '',
        f"Generated from `acceptance-matrix.json` ({data['schema']}). Phase verdict: "
        f"`{data['phase_verdict']}`.",
        '',
        '| ID | Condition | Status | Observation | Evidence |',
        '|---|---|---|---|---|',
    ]
    counts: dict[str, int] = {}
    for row in data['rows']:
        counts[row['status']] = counts.get(row['status'], 0) + 1
        evidence = f"`{row['evidence_path']}`"
        if row.get('evidence_location'):
            evidence += f" - {row['evidence_location']}"
        lines.append(f"| {row['id']} | {row['condition']} | {row['status']} | {row['observation']} | {evidence} |")
    lines += ['', 'Status counts: ' + ', '.join(f'{key}={value}' for key, value in sorted(counts.items())) + '.', '']
    if data.get('not_run'):
        lines += ['## NOT_RUN registry', '', '| ID | Work | Reason |', '|---|---|---|']
        for row in data['not_run']:
            lines.append(f"| {row['id']} | {row['work']} | {row['reason']} |")
        lines += ['']
    lines += ['No historical or parent status is promoted by this matrix.', '']
    (ROOT / 'acceptance-matrix.md').write_text('\n'.join(lines))
    print('wrote acceptance-matrix.md')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
