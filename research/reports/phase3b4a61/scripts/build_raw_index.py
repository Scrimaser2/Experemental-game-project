#!/usr/bin/env python3
"""Index the raw delivery: role, bytes and SHA-256 for every staged raw file."""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

ROLES = {
    'plan': 'frozen measurement plan digest',
    'environment': 'host, JVM and toolchain capture',
    'smoke': 'smoke run (excluded from the baseline)',
    'line-L': 'three fork JVMs, raw evidence and analysis',
    'regression': 'Gradle/Python regression logs',
    'junit': 'JUnit XML from the 6.1 test tasks',
    'detekt': 'seven Detekt XML reports',
    'task-attribution': 'per-task outcome ledger and its Gradle graph/log sources',
    'numerical-pins': 'global/regional/headless pin recomputation',
    'audit-56-01': 'GL reference provenance worktree state',
    'audit-56-04': 'GL full-mode personal re-check',
}


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1 << 20), b''):
            digest.update(block)
    return digest.hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('root', type=Path)
    parser.add_argument('--out', type=Path, required=True)
    args = parser.parse_args()
    root = args.root.resolve()
    files = []
    for path in sorted(root.rglob('*')):
        if not path.is_file():
            continue
        relative = path.relative_to(root).as_posix()
        top = relative.split('/')[0]
        files.append({'path': relative, 'role': ROLES.get(top, 'other'),
                      'bytes': path.stat().st_size, 'sha256': sha256_file(path)})
    payload = {'schema': 'rpg-raw-index/1', 'root': root.name, 'file_count': len(files),
               'total_bytes': sum(row['bytes'] for row in files), 'files': files}
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(payload, indent=2, sort_keys=True) + '\n')
    print(f"wrote {args.out}: {len(files)} files, {payload['total_bytes']} bytes")
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
