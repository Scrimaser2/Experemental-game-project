#!/usr/bin/env python3
"""Build manifest.json + manifest.sha256 for the phase3b4a61 report tree.

The manifest lists every regular file (relative POSIX path, byte size and
SHA-256), sorted, and excludes the manifest itself and its sidecar. A file that
disappears or changes after the manifest is written is detected by re-checking.
"""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

EXCLUDED = {'manifest.json', 'manifest.sha256'}


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1 << 20), b''):
            digest.update(block)
    return digest.hexdigest()


def build(root: Path) -> dict:
    files = []
    for path in sorted(root.rglob('*')):
        if not path.is_file():
            continue
        relative = path.relative_to(root).as_posix()
        if relative in EXCLUDED:
            continue
        files.append({'path': relative, 'bytes': path.stat().st_size, 'sha256': sha256_file(path)})
    return {'schema': 'rpg-report-manifest/1', 'root': root.name, 'file_count': len(files), 'files': files}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('root', type=Path)
    parser.add_argument('--check', action='store_true', help='verify instead of writing')
    args = parser.parse_args()
    root = args.root.resolve()
    manifest_path = root / 'manifest.json'
    if args.check:
        recorded = json.loads(manifest_path.read_text())
        current = build(root)
        by_path = {row['path']: row for row in recorded['files']}
        now = {row['path']: row for row in current['files']}
        problems = []
        for path in sorted(set(by_path) | set(now)):
            if path not in by_path:
                problems.append(f'added: {path}')
            elif path not in now:
                problems.append(f'removed: {path}')
            elif by_path[path] != now[path]:
                problems.append(f'changed: {path}')
        if problems:
            print('\n'.join(problems))
            return 2
        print(f'manifest verified: {len(now)} files')
        return 0
    manifest = build(root)
    manifest_path.write_text(json.dumps(manifest, indent=2, sort_keys=True) + '\n')
    (root / 'manifest.sha256').write_text(f"{sha256_file(manifest_path)}  manifest.json\n")
    print(f"wrote {manifest_path} ({manifest['file_count']} files)")
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
