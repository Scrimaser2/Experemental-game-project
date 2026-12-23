#!/usr/bin/env python3
"""N01-N12 controls for the 6.1 line-L evidence layer.

Each control runs on a disposable copy of the three measured forks; the original
evidence is never modified. The ledger records the source case, the mutation,
the actual decision, the exit code and the diagnostic.
"""

from __future__ import annotations

import csv
import gzip
import json
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

REPORT = Path(__file__).resolve().parents[1]
REPO = REPORT.parents[2]
RUNS = Path('/Users/redcollar/Desktop/rpg_dev/phase3b4a61-work/runs/L-20261223')
PLAN = REPORT / 'measurement-plan.json'
HISTORICAL = REPO / 'research/reports/phase3b4a41b3/results/phase3b4a41b3-results/runs/preflight-C-r1-p2-20261210T111340Z/evidence/field-hashes.csv'
sys.path.insert(0, str(Path(__file__).resolve().parent))
sys.path.insert(0, str(REPO / 'benchmarks/scripts'))

import verify_local_series as vls  # noqa: E402
import independent_repeatability as indep  # noqa: E402
from benchmark_protocol import repeatability_gate  # noqa: E402

LEDGER: list[dict[str, str]] = []


def record(control: str, probe: str, mutation: str, expected: str, actual: str, detail: str = "") -> None:
    status = 'PASS' if expected == actual else 'FAIL'
    LEDGER.append({'control': control, 'probe': probe, 'mutation': mutation,
                   'expected': expected, 'actual': actual, 'status': status, 'diagnostic': detail})
    print(f"{control} {status}: expected={expected} actual={actual} {detail}")


def load_plan() -> dict:
    plan = json.loads(PLAN.read_text())
    plan['frozen_sha256'] = vls.sha256_file(PLAN)
    return plan


def fresh_root(workspace: Path, name: str, forks=('fork1', 'fork2', 'fork3')) -> Path:
    root = workspace / name
    for fork in forks:
        shutil.copytree(RUNS / fork, root / fork)
    return root


def rewrite_evidence(fork: Path, mutate) -> None:
    path = fork / 'evidence/runtime-evidence.csv.gz'
    with gzip.open(path, 'rt', encoding='utf-8', newline='') as stream:
        rows = list(csv.reader(stream))
    rows = mutate(rows)
    with gzip.open(path, 'wt', encoding='utf-8', newline='') as stream:
        writer = csv.writer(stream, lineterminator='\n')
        writer.writerows(rows)


def validate(root: Path, forks=('fork1', 'fork2', 'fork3'), pins=True) -> dict:
    plan = load_plan()
    historical = vls.load_historical_hashes(HISTORICAL) if pins else None
    return vls.validate_series(plan, [root / fork for fork in forks], historical)


def main() -> int:
    workspace = Path(tempfile.mkdtemp(prefix='phase3b4a61-controls-'))
    plan = load_plan()

    # N01 - full unchanged sample reproduces the original decision.
    root = fresh_root(workspace, 'n01')
    result = validate(root)
    record('N01', 'full unchanged series', 'none', 'VALID', result['status'],
           f"pins={result.get('historical_pins_compared')} mismatched={result.get('historical_pins_mismatched')}")

    # N02 - empty file and a symmetrically missing scenario.
    root = fresh_root(workspace, 'n02a')
    (root / 'fork1/evidence/runtime-evidence.csv.gz').write_bytes(b'')
    result = validate(root)
    record('N02a', 'empty evidence file', 'zero-byte runtime-evidence.csv.gz', 'INVALID', result['status'],
           result['errors'][0] if result['errors'] else '')
    root = fresh_root(workspace, 'n02b')
    for fork in ('fork1', 'fork2', 'fork3'):
        rewrite_evidence(root / fork, lambda rows: [r for r in rows if not (r[0] == 'adaptive-routing' and r[3] == 'uncached')])
    result = validate(root)
    record('N02b', 'missing scenario/mode in all forks', 'delete adaptive-routing/uncached rows', 'INVALID',
           result['status'], result['errors'][0] if result['errors'] else '')

    # N03 - duplicate key instead of a missing observation, same row count.
    root = fresh_root(workspace, 'n03')
    def duplicate(rows):
        source = [r for r in rows if r[0] == 'adaptive-routing' and r[3] == 'uncached' and r[5] == '8'][0]
        return [source if (r[0] == 'adaptive-routing' and r[3] == 'uncached' and r[5] == '9') else r for r in rows]
    rewrite_evidence(root / 'fork1', duplicate)
    result = validate(root)
    record('N03', 'duplicate key, unchanged row count', 'sample 9 replaced by a second sample 8', 'INVALID',
           result['status'], result['errors'][0] if result['errors'] else '')

    # N04 - missing fork or one process repeated under a new name.
    root = fresh_root(workspace, 'n04a')
    result = validate(root, forks=('fork1', 'fork2'))
    record('N04a', 'one fork missing', 'validate two forks only', 'INCOMPLETE', result['status'],
           result['errors'][0] if result['errors'] else '')
    root = fresh_root(workspace, 'n04b')
    shutil.rmtree(root / 'fork3')
    shutil.copytree(root / 'fork2', root / 'fork3')
    result = validate(root)
    record('N04b', 'same process under a new fork name', 'fork3 := fork2', 'INVALID', result['status'],
           next((e for e in result['errors'] if 'PIDs' in e), ''))

    # N05 - warm-up inside measurements, mode swap, seed swap.
    root = fresh_root(workspace, 'n05a')
    def swap_mode(rows):
        rows[0][3] = 'shared-contracts'
        return rows
    rewrite_evidence(root / 'fork1', swap_mode)
    result = validate(root)
    record('N05a', 'mode substitution', 'first row mode changed', 'INVALID', result['status'],
           result['errors'][0] if result['errors'] else '')
    root = fresh_root(workspace, 'n05b')
    def swap_seed(rows):
        rows[0][1] = '24301'
        return rows
    rewrite_evidence(root / 'fork1', swap_seed)
    result = validate(root)
    record('N05b', 'seed substitution', 'first row seed changed', 'INVALID', result['status'],
           result['errors'][0] if result['errors'] else '')
    root = fresh_root(workspace, 'n05c')
    def inject_warmup(rows):
        clone = list(rows[0]); clone[5] = '10'
        return rows + [clone]
    rewrite_evidence(root / 'fork1', inject_warmup)
    result = validate(root)
    record('N05c', 'warm-up injected into measurements', 'extra row with sample index 10', 'INVALID',
           result['status'], result['errors'][0] if result['errors'] else '')

    # N06 - SUMMARY instead of FULL, truncated stream, broken row count.
    root = fresh_root(workspace, 'n06a')
    path = root / 'fork1/evidence/research-export-summary.json'
    summary = json.loads(path.read_text()); summary['mode'] = 'SUMMARY'; path.write_text(json.dumps(summary))
    result = validate(root)
    record('N06a', 'FULL replaced by SUMMARY', 'export summary mode', 'INVALID', result['status'],
           result['errors'][0] if result['errors'] else '')
    root = fresh_root(workspace, 'n06b')
    path = root / 'fork1/evidence/runtime-evidence.csv.gz'
    data = path.read_bytes(); path.write_bytes(data[:len(data) // 2])
    result = validate(root)
    record('N06b', 'truncated evidence stream', 'half of the gzip file', 'INVALID', result['status'],
           result['errors'][0] if result['errors'] else '')
    root = fresh_root(workspace, 'n06c')
    rewrite_evidence(root / 'fork1', lambda rows: rows[:-1])
    result = validate(root)
    record('N06c', 'row count broken', 'last evidence row removed', 'INVALID', result['status'],
           result['errors'][0] if result['errors'] else '')

    # N07 - harness, revision, JVM flags, plan changed.
    for control, key, value in (('N07a', 'harness_sha256', '0' * 64),
                                ('N07b', 'benchmark_revision', '0' * 40),
                                ('N07c', 'jvm_input_arguments', '-Xmx2g')):
        root = fresh_root(workspace, control.lower())
        path = root / 'fork1/evidence/runtime-environment.properties'
        props = vls.read_properties(path)
        props[key] = value
        path.write_text(''.join(f"{k}={v}\n" for k, v in props.items()))
        result = validate(root)
        record(control, 'runtime identity changed', f'{key} mutated', 'INVALID', result['status'],
               result['errors'][0] if result['errors'] else '')
    root = fresh_root(workspace, 'n07d')
    meta = vls.read_properties(root / 'fork1/run-meta.txt')
    meta['plan_sha256'] = 'f' * 64
    (root / 'fork1/run-meta.txt').write_text(''.join(f"{k}={v}\n" for k, v in meta.items()))
    result = validate(root)
    record('N07d', 'plan identity changed', 'run-meta plan digest mutated', 'INVALID', result['status'],
           result['errors'][0] if result['errors'] else '')

    # N08 - numerical output changed or RG05 status lost.
    root = fresh_root(workspace, 'n08a')
    path = root / 'fork1/evidence/field-hashes.csv'
    lines = path.read_text().splitlines()
    fields = next(csv.reader([lines[1]])); fields[-1] = '0' * 64
    import io
    buffer = io.StringIO()
    csv.writer(buffer, lineterminator='').writerow(fields)
    lines[1] = buffer.getvalue()
    path.write_text('\n'.join(lines) + '\n')
    result = validate(root)
    record('N08a', 'numerical output changed', 'one field hash mutated', 'INVALID', result['status'],
           next((e for e in result['errors'] if 'historical' in e), result['errors'][0] if result['errors'] else ''))
    root = fresh_root(workspace, 'n08b')
    def lose_rg05(rows):
        for row in rows:
            if row[0] == 'known-unsatisfied':
                row[4] = 'PASS'
        return rows
    rewrite_evidence(root / 'fork1', lose_rg05)
    result = validate(root)
    record('N08b', 'RG05 restriction status lost', 'UNSATISFIED_CONSTRAINTS -> PASS', 'INVALID', result['status'],
           next((e for e in result['errors'] if 'RG05' in e), ''))

    # N09 - below, at and above the 5% boundary, plus zero denominator.
    def process(value):
        return {('case', 'mode', 'metrics'): {'wall_ms': value, 'thread_cpu_ms': 1.0, 'allocated_bytes': 1.0}}
    def process_independent(value):
        return {('case', 'mode'): {'wall_ms': value, 'thread_cpu_ms': 1.0, 'allocated_bytes': 1.0}}
    for label, values, expected in (('below', [100.0, 104.9, 101.0], 'PASS'),
                                    ('at', [100.0, 105.0, 102.0], 'FAIL'),
                                    ('above', [100.0, 105.1, 102.0], 'FAIL'),
                                    ('zero', [0.0, 10.0, 10.0], 'FAIL')):
        ok, _ = repeatability_gate([process(v) for v in values], 0.05)
        main_decision = 'PASS' if ok else 'FAIL'
        ok_i, _ = indep.gate([process_independent(v) for v in values], 0.05)
        independent_decision = 'PASS' if ok_i else 'FAIL'
        # The 'at' case documents IEEE-754: 105/100-1 == 0.05000000000000004 > 0.05,
        # so the mathematically inclusive 5% boundary is not attainable in doubles.
        record('N09', f'boundary {label}', f'process medians {values}',
               f'main={expected},independent={expected}',
               f'main={main_decision},independent={independent_decision}')

    # N10 - one metric of one pair over the threshold with a good average.
    processes = []
    for index in range(3):
        data = {('ok-case', 'uncached', 'metrics'): {'wall_ms': 100.0, 'thread_cpu_ms': 100.0, 'allocated_bytes': 100.0},
                ('bad-case', 'uncached', 'metrics'): {'wall_ms': [100.0, 100.0, 106.0][index],
                                                      'thread_cpu_ms': 100.0, 'allocated_bytes': 100.0}}
        processes.append(data)
    ok, _ = repeatability_gate(processes, 0.05)
    record('N10', 'single pair/metric over threshold', 'bad-case wall_ms 106 vs 100', 'FAIL', 'PASS' if ok else 'FAIL')

    # N11 - an old PASS result must not survive a later invalid input.
    root = fresh_root(workspace, 'n11')
    stale = root / 'analysis.json'
    stale.write_text(json.dumps({'status': 'PASS'}))
    rewrite_evidence(root / 'fork1', lambda rows: rows[:-1])
    result = validate(root)
    fresh = {'status': result['status']}
    record('N11', 'error after a successful run', 'stale PASS analysis beside broken evidence', 'INVALID',
           fresh['status'], 'old PASS is not reused; the analysis is recomputed from sources')

    # N12 - receipt results changed without changing the sources.
    receipt_source = REPO / 'research/reports/phase3b4a56/raw/gl-fresh/receipt.json'
    receipt_copy = workspace / 'receipt-tampered.json'
    receipt = json.loads(receipt_source.read_text())
    receipt['results']['PIXELS_EQUIVALENT'] = 'FAIL'
    receipt_copy.write_text(json.dumps(receipt))
    verify = subprocess.run([
        sys.executable, str(REPO / 'tools/rendering/verify_gl_qualification.py'),
        str(REPO / 'research/reports/phase3b4a56/raw/gl-fresh/reference-report.json'),
        str(REPO / 'research/reports/phase3b4a56/raw/gl-fresh/candidate-report.json'),
        '--mode', 'report', '--verify-receipt', str(receipt_copy),
    ], text=True, capture_output=True)
    record('N12', 'receipt results edited, sources unchanged', 'PIXELS_EQUIVALENT -> FAIL in a receipt copy',
           'REJECTED', 'REJECTED' if verify.returncode != 0 else 'ACCEPTED',
           (verify.stdout + verify.stderr).strip().splitlines()[-1] if (verify.stdout + verify.stderr).strip() else '')

    ledger = REPORT / 'raw' / 'controls-ledger.csv'
    ledger.parent.mkdir(parents=True, exist_ok=True)
    with ledger.open('w', newline='') as stream:
        writer = csv.DictWriter(stream, fieldnames=['control', 'probe', 'mutation', 'expected', 'actual', 'status', 'diagnostic'])
        writer.writeheader(); writer.writerows(LEDGER)
    failed = [row for row in LEDGER if row['status'] != 'PASS']
    print(f"\n{len(LEDGER) - len(failed)}/{len(LEDGER)} controls as expected; workspace {workspace}")
    return 1 if failed else 0


if __name__ == '__main__':
    raise SystemExit(main())
