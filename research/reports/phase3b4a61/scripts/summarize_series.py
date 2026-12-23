#!/usr/bin/env python3
"""Descriptive 6.1 line-L summary: within-fork and between-fork statistics.

Emits baseline-summary.csv with one row per fork/case/mode/metric (descriptive
statistics) and one row per case/mode/metric (three process medians, relative
spread and the 5% decision). It does not import the project decision helper.
"""

from __future__ import annotations

import csv
import json
import math
import statistics
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import independent_repeatability as indep  # noqa: E402

RUNS = Path('/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/runs/L-20261223')
OUT = Path(__file__).resolve().parents[1] / 'baseline-summary.csv'
FORKS = ('fork1', 'fork2', 'fork3')
SIZE = 'region=16000m;cell=250m;world=175'


def descriptive(values: list[float]) -> dict:
    mean = statistics.fmean(values)
    sd = statistics.stdev(values) if len(values) > 1 else 0.0
    return {'n': len(values), 'min': min(values), 'median': statistics.median(values), 'max': max(values),
            'mean': mean, 'sd': sd, 'cv': (sd / mean) if mean else math.inf}


def main() -> int:
    rows = []
    per_fork = {}
    for fork in FORKS:
        samples = indep.read_fork(RUNS / fork / 'evidence/runtime-evidence.csv.gz')
        grouped: dict[tuple[str, str], dict[str, list[float]]] = {}
        for row in samples:
            bucket = grouped.setdefault((row['case'], row['mode']), {'wall_ms': [], 'thread_cpu_ms': [], 'allocated_bytes': []})
            bucket['wall_ms'].append(float(row['nanos']) / 1e6)
            bucket['thread_cpu_ms'].append(float(row['thread_cpu_nanos']) / 1e6)
            bucket['allocated_bytes'].append(float(row['allocated_bytes']))
        per_fork[fork] = {}
        for (case, mode), metrics in grouped.items():
            per_fork[fork][(case, mode)] = {}
            for metric, values in metrics.items():
                unit = 'bytes' if metric == 'allocated_bytes' else 'ms'
                stats = descriptive(values)
                per_fork[fork][(case, mode)][metric] = stats['median']
                rows.append({'scope': 'within-fork', 'campaign': 'L', 'scenario': case, 'mode': mode,
                             'seed': '', 'size': SIZE, 'fork': fork, 'metric': metric, 'unit': unit,
                             'n': stats['n'], 'min': f"{stats['min']:.6f}", 'median': f"{stats['median']:.6f}",
                             'max': f"{stats['max']:.6f}", 'mean': f"{stats['mean']:.6f}",
                             'sd': f"{stats['sd']:.6f}", 'cv': f"{stats['cv']:.6f}",
                             'relative_spread': '', 'threshold': '', 'decision': ''})
    keys = sorted(per_fork['fork1'])
    for key in keys:
        for metric in ('wall_ms', 'thread_cpu_ms', 'allocated_bytes'):
            values = [per_fork[fork][key][metric] for fork in FORKS]
            spread = max(values) / min(values) - 1 if min(values) > 0 else math.inf
            unit = 'bytes' if metric == 'allocated_bytes' else 'ms'
            rows.append({'scope': 'between-fork', 'campaign': 'L', 'scenario': key[0], 'mode': key[1],
                         'seed': '', 'size': SIZE, 'fork': 'fork1|fork2|fork3', 'metric': metric, 'unit': unit,
                         'n': len(values), 'min': f'{min(values):.6f}', 'median': f'{statistics.median(values):.6f}',
                         'max': f'{max(values):.6f}', 'mean': f'{statistics.fmean(values):.6f}',
                         'sd': f'{(statistics.stdev(values) if len(values) > 1 else 0.0):.6f}',
                         'cv': f'{(statistics.stdev(values) / statistics.fmean(values) if statistics.fmean(values) else math.inf):.6f}',
                         'relative_spread': f'{spread:.6f}', 'threshold': '0.05',
                         'decision': 'PASS' if spread <= 0.05 else 'FAIL'})
    with OUT.open('w', newline='') as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)
    print(f"wrote {OUT} ({len(rows)} rows)")
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
