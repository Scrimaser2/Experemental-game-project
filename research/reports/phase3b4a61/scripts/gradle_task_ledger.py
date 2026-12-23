#!/usr/bin/env python3
"""Build a per-task attribution ledger from a Gradle --info log.

The task graph (from `check --dry-run`) is kept separate from the observed
outcomes. An exit code alone never assigns an outcome to a task: every row is
derived from its own `> Task :path [OUTCOME]` line in the log.

Outcomes: EXECUTED, UP-TO-DATE, FROM-CACHE, NO-SOURCE, SKIPPED, FAILED,
NOT_OBSERVED (in the graph but no outcome line).

Usage: gradle_task_ledger.py --graph dry-run.log --execution info.log --out ledger.csv
"""

from __future__ import annotations

import argparse
import csv
import re

TASK_LINE = re.compile(r'^> Task (?P<path>:\S+?)(?: (?P<outcome>[A-Z-]+))?$')
GRAPH_LINE = re.compile(r'^(?P<path>:\S+) (?P<outcome>[A-Z-]+)$')
OUTCOME_MAP = {
    None: 'EXECUTED', 'SKIPPED': 'SKIPPED', 'UP-TO-DATE': 'UP-TO-DATE',
    'FROM-CACHE': 'FROM-CACHE', 'NO-SOURCE': 'NO-SOURCE', 'FAILED': 'FAILED',
}
SKIP_REASON = [
    re.compile(r"Skipping task '(?P<path>:[^']+)' as (?P<reason>.*)$"),
    re.compile(r"Task '(?P<path>:[^']+)' is not up-to-date because (?P<reason>.*)$"),
]
OUTPUT_HINTS = [
    (':test', '<project>/build/test-results/<task>/'),
    (':detekt', '<project>/build/reports/detekt/'),
    (':check', 'no direct output (lifecycle)'),
    (':assemble', 'no direct output (lifecycle)'),
]


def parse_graph(path: str) -> dict[str, str]:
    graph = {}
    with open(path, encoding='utf-8', errors='replace') as stream:
        for line in stream:
            match = GRAPH_LINE.match(line.rstrip('\n'))
            if match:
                graph[match.group('path')] = match.group('outcome')
    return graph


def parse_execution(path: str) -> tuple[dict[str, str], dict[str, str]]:
    outcomes: dict[str, str] = {}
    reasons: dict[str, str] = {}
    with open(path, encoding='utf-8', errors='replace') as stream:
        for line in stream:
            stripped = line.rstrip('\n')
            match = TASK_LINE.match(stripped)
            if match:
                outcomes[match.group('path')] = OUTCOME_MAP.get(match.group('outcome'), 'NOT_OBSERVED')
                continue
            for pattern in SKIP_REASON:
                reason = pattern.match(stripped)
                if reason:
                    reasons.setdefault(reason.group('path'), reason.group('reason'))
                    break
    return outcomes, reasons


def origin(path: str) -> str:
    parts = path.strip(':').split(':')
    if len(parts) == 1:
        return 'root project'
    return f"project :{parts[0]}"


def output_hint(path: str) -> str:
    for suffix, hint in OUTPUT_HINTS:
        if path.endswith(suffix):
            return hint
    return 'NOT_RECORDED'


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--graph', required=True, help='./gradlew check --dry-run output')
    parser.add_argument('--execution', required=True, help='./gradlew check --info output')
    parser.add_argument('--out', required=True)
    args = parser.parse_args()
    graph = parse_graph(args.graph)
    outcomes, reasons = parse_execution(args.execution)
    rows = []
    for path in sorted(set(graph) | set(outcomes)):
        rows.append({
            'task_path': path,
            'in_dry_run_graph': 'yes' if path in graph else 'no',
            'execution_outcome': outcomes.get(path, 'NOT_OBSERVED'),
            'skip_reason': reasons.get(path, ''),
            'origin': origin(path),
            'output_path': output_hint(path),
        })
    with open(args.out, 'w', newline='') as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)
    counts: dict[str, int] = {}
    for row in rows:
        counts[row['execution_outcome']] = counts.get(row['execution_outcome'], 0) + 1
    print(f"wrote {args.out}: {len(rows)} tasks; outcomes {sorted(counts.items())}; "
          f"dry-run graph {len(graph)} tasks")
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
