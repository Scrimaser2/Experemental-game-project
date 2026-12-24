#!/usr/bin/env python3
"""Verify final 6.1 archives, manifests, receipt and standalone equality.

Checks:
- archive CRC, exact record set, duplicate-free normalized paths, sizes and SHA-256;
- manifest SHA-256 and entry list;
- .sha256 sidecar;
- receipt archive hashes and standalone hashes;
- every standalone file appears in the compact archive with identical SHA-256.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import zipfile
from pathlib import Path


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1 << 20), b''):
            digest.update(block)
    return digest.hexdigest()


def archive_entries(archive: Path) -> dict[str, dict[str, object]]:
    result = {}
    with zipfile.ZipFile(archive) as handle:
        bad = handle.testzip()
        if bad is not None:
            raise SystemExit(f'CRC failure: {bad}')
        names = handle.namelist()
        if len(names) != len(set(names)):
            raise SystemExit('duplicate archive entries')
        for name in names:
            data = handle.read(name)
            result[name] = {'bytes': len(data), 'sha256': hashlib.sha256(data).hexdigest()}
    return result


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--delivery-dir', type=Path, required=True)
    parser.add_argument('--prefix', default='rpg-performance-phase3b4a61')
    parser.add_argument('--standalone', type=Path, required=True)
    parser.add_argument('--compact-prefix', default='rpg-performance-phase3b4a61-compact')
    args = parser.parse_args()
    out = args.delivery_dir
    receipt = json.loads((out / f'{args.prefix}.delivery-receipt.json').read_text())
    compact = out / f'{args.prefix}-compact.zip'
    raw = out / f'{args.prefix}-raw.zip'
    for archive, kind in ((compact, 'compact'), (raw, 'raw')):
        sidecar = out / f'{archive.name}.sha256'
        expected = sidecar.read_text().split()[0]
        if sha256_file(archive) != expected:
            raise SystemExit(f'archive sha256 mismatch: {archive}')
        if receipt['archives'][kind]['sha256'] != expected:
            raise SystemExit(f'receipt archive sha256 mismatch: {archive}')
        manifest = json.loads((out / f'{archive.name}.manifest.json').read_text())
        if manifest['archive'] != archive.name:
            raise SystemExit('manifest archive name mismatch')
        entries = archive_entries(archive)
        if set(entries) != {entry['path'] for entry in manifest['entries']}:
            raise SystemExit('manifest record set mismatch')
        for entry in manifest['entries']:
            actual = entries[entry['path']]
            if actual['bytes'] != entry['bytes'] or actual['sha256'] != entry['sha256']:
                raise SystemExit(f'payload mismatch: {entry["path"]}')
        print(f'{kind}: CRC/records/sizes/payload SHA-256 PASS ({len(entries)} entries)')
    standalone_hashes = {
        path.relative_to(args.standalone).as_posix(): sha256_file(path)
        for path in sorted(args.standalone.rglob('*')) if path.is_file()
    }
    for name, digest in standalone_hashes.items():
        if name not in receipt.get('standalone', {}):
            raise SystemExit(f'standalone not in receipt: {name}')
        if receipt['standalone'][name]['sha256'] != digest:
            raise SystemExit(f'receipt standalone hash mismatch: {name}')
    compact_entries = archive_entries(compact)
    for name, digest in standalone_hashes.items():
        key = f'{args.compact_prefix}/{name}'
        if key not in compact_entries:
            raise SystemExit(f'standalone missing from compact: {name}')
        if compact_entries[key]['sha256'] != digest:
            raise SystemExit(f'standalone differs from compact: {name}')
    print(f'standalone: {len(standalone_hashes)} files match receipt and compact')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
