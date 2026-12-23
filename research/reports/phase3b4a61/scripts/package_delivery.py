#!/usr/bin/env python3
"""Build and independently verify the Phase 3B.4a.6.1 compact and raw deliveries.

- Deterministic ZIP entries (sorted, fixed timestamp, no duplicate paths).
- A per-archive manifest (path, bytes, sha256) is written next to the archive.
- Verification re-opens the archive: CRC (testzip), exact record set, sizes and
  per-payload SHA-256 are compared against the manifest.
- Archive SHA-256 is written to a .sha256 sidecar.
- The delivery receipt lives outside the archives so archive hashes cannot
  depend on each other or on the receipt itself.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import zipfile
from pathlib import Path

FIXED_DATE = (1980, 1, 1, 0, 0, 0)


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1 << 20), b''):
            digest.update(block)
    return digest.hexdigest()


def build_archive(root: Path, files: list[Path], archive: Path, prefix: str) -> dict:
    entries = []
    with zipfile.ZipFile(archive, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=9) as handle:
        for path in sorted(files):
            relative = path.relative_to(root).as_posix()
            name = f"{prefix}/{relative}"
            info = zipfile.ZipInfo(name, date_time=FIXED_DATE)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            data = path.read_bytes()
            handle.writestr(info, data)
            entries.append({'path': name, 'bytes': len(data), 'sha256': hashlib.sha256(data).hexdigest()})
    manifest = {'schema': 'rpg-delivery-manifest/1', 'archive': archive.name, 'prefix': prefix,
                'file_count': len(entries), 'entries': entries}
    manifest_path = archive.with_suffix(archive.suffix + '.manifest.json')
    manifest_path.write_text(json.dumps(manifest, indent=2, sort_keys=True) + '\n')
    return manifest


def verify_archive(archive: Path, manifest: dict) -> list[str]:
    problems = []
    with zipfile.ZipFile(archive) as handle:
        bad = handle.testzip()
        if bad is not None:
            problems.append(f'CRC failure: {bad}')
        names = handle.namelist()
        if len(names) != len(set(names)):
            problems.append('duplicate archive entries')
        expected = {entry['path']: entry for entry in manifest['entries']}
        actual = set(names)
        for name in sorted(set(expected) - actual):
            problems.append(f'missing entry: {name}')
        for name in sorted(actual - set(expected)):
            problems.append(f'unexpected entry: {name}')
        for name in sorted(set(expected) & actual):
            data = handle.read(name)
            if len(data) != expected[name]['bytes']:
                problems.append(f'size mismatch: {name}')
            if hashlib.sha256(data).hexdigest() != expected[name]['sha256']:
                problems.append(f'sha256 mismatch: {name}')
    return problems


def collect(root: Path, selected: list[str] | None) -> list[Path]:
    files = sorted(path for path in root.rglob('*') if path.is_file())
    if selected is None:
        return files
    wanted = set(selected)
    present = {path.relative_to(root).as_posix() for path in files}
    missing = sorted(wanted - present)
    if missing:
        raise SystemExit(f'declared files are missing under {root}: {missing}')
    return [path for path in files if path.relative_to(root).as_posix() in wanted]


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--delivery-dir', type=Path, required=True)
    parser.add_argument('--compact-root', type=Path, required=True)
    parser.add_argument('--compact-list', type=Path, help='one relative path per line; default all files')
    parser.add_argument('--raw-root', type=Path, required=True)
    parser.add_argument('--standalone-root', type=Path, required=True)
    parser.add_argument('--prefix', default='rpg-performance-phase3b4a61')
    args = parser.parse_args()
    out = args.delivery_dir.resolve()
    out.mkdir(parents=True, exist_ok=True)
    compact_files = None
    if args.compact_list:
        compact_files = [line.strip() for line in args.compact_list.read_text().splitlines()
                         if line.strip() and not line.startswith('#')]
    receipt = {'schema': 'rpg-delivery-receipt/1', 'phase': '3B.4a.6.1', 'archives': {}, 'standalone': {}}
    for kind, root, selected in (('compact', args.compact_root, compact_files), ('raw', args.raw_root, None)):
        archive = out / f"{args.prefix}-{kind}.zip"
        files = collect(root.resolve(), selected)
        manifest = build_archive(root.resolve(), files, archive, f"{args.prefix}-{kind}")
        problems = verify_archive(archive, manifest)
        if problems:
            print('\n'.join(problems))
            return 2
        digest = sha256_file(archive)
        (out / f"{archive.name}.sha256").write_text(f"{digest}  {archive.name}\n")
        receipt['archives'][kind] = {
            'path': archive.name, 'bytes': archive.stat().st_size, 'sha256': digest,
            'manifest': archive.name + '.manifest.json',
            'manifest_sha256': sha256_file(archive.with_suffix(archive.suffix + '.manifest.json')),
            'entries': manifest['file_count'], 'verified': {'crc': 'PASS', 'records': 'PASS',
                                                            'sizes': 'PASS', 'payload_sha256': 'PASS'},
        }
        print(f"{kind}: {archive} {digest} ({manifest['file_count']} entries verified)")
    for path in sorted(args.standalone_root.resolve().rglob('*')):
        if path.is_file():
            receipt['standalone'][path.relative_to(args.standalone_root.resolve()).as_posix()] = {
                'bytes': path.stat().st_size, 'sha256': sha256_file(path)}
    receipt_path = out / f"{args.prefix}.delivery-receipt.json"
    receipt_path.write_text(json.dumps(receipt, indent=2, sort_keys=True) + '\n')
    print(f'receipt: {receipt_path}')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
