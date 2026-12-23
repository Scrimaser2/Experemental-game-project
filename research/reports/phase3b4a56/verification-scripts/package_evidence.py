#!/usr/bin/env python3
"""Package and independently verify a phase evidence archive (reused from 5.5).

The manifest lists every payload file (path, bytes, sha256) and never includes
its own two records. The ZIP is written deterministically and then reopened for
CRC, path-normalization, closure, payload hash and standalone-copy checks.
"""

import argparse
import hashlib
import json
import os
import re
import sys
import zipfile
from pathlib import Path

EXCLUDED = {"manifest.json", "manifest.sha256"}
FIXED_TIME = (1980, 1, 1, 0, 0, 0)


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def payload_files(root):
    root = Path(root)
    files = []
    for path in sorted(root.rglob("*")):
        if path.is_file():
            relative = path.relative_to(root).as_posix()
            if relative not in EXCLUDED:
                files.append((relative, path))
    return files


def build_manifest(root, verdict, implementation_commit, phase_start_commit, external_artifacts):
    entries = []
    for relative, path in payload_files(root):
        data = path.read_bytes()
        entries.append({"path": relative, "bytes": len(data), "sha256": sha256_bytes(data)})
    manifest = {
        "schemaVersion": 1,
        "verdict": verdict,
        "phaseStartCommit": phase_start_commit,
        "implementationCommit": implementation_commit,
        "payloadCount": len(entries),
        "payloadBytes": sum(entry["bytes"] for entry in entries),
        "payload": entries,
    }
    if external_artifacts:
        manifest["externalArtifacts"] = external_artifacts
    return manifest


def write_deterministic_zip(root, manifest, output):
    root = Path(root)
    files = payload_files(root)
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for relative, path in files:
            info = zipfile.ZipInfo(relative, date_time=FIXED_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = (0o644 & 0xFFFF) << 16
            archive.writestr(info, path.read_bytes())
        manifest_bytes = (json.dumps(manifest, indent=2, sort_keys=False) + "\n").encode()
        info = zipfile.ZipInfo("manifest.json", date_time=FIXED_TIME)
        info.compress_type = zipfile.ZIP_DEFLATED
        info.external_attr = (0o644 & 0xFFFF) << 16
        archive.writestr(info, manifest_bytes)
        manifest_sha = f"{sha256_bytes(manifest_bytes)}  manifest.json\n".encode()
        info = zipfile.ZipInfo("manifest.sha256", date_time=FIXED_TIME)
        info.compress_type = zipfile.ZIP_DEFLATED
        info.external_attr = (0o644 & 0xFFFF) << 16
        archive.writestr(info, manifest_sha)


def verify_zip(root, archive_path, standalone):
    root = Path(root)
    problems = []
    with zipfile.ZipFile(archive_path) as archive:
        bad_crc = archive.testzip()
        if bad_crc is not None:
            problems.append(f"CRC failure: {bad_crc}")
        names = archive.namelist()
        normalized = []
        for name in names:
            if name.startswith("/") or "\\" in name or re.match(r"^[A-Za-z]:", name):
                problems.append(f"non-relative path: {name}")
            parts = name.split("/")
            if ".." in parts or "." in parts:
                problems.append(f"traversal path: {name}")
            normalized_name = name
            if normalized_name in normalized:
                problems.append(f"duplicate path: {name}")
            normalized.append(normalized_name)
        expected = {relative for relative, _ in payload_files(root)} | {"manifest.json", "manifest.sha256"}
        actual = set(names)
        if expected - actual:
            problems.append(f"missing from archive: {sorted(expected - actual)}")
        if actual - expected:
            problems.append(f"unexpected in archive: {sorted(actual - expected)}")
        manifest_bytes = archive.read("manifest.json")
        manifest = json.loads(manifest_bytes)
        manifest_record = archive.read("manifest.sha256").decode()
        if manifest_record != f"{sha256_bytes(manifest_bytes)}  manifest.json\n":
            problems.append("manifest.sha256 does not match manifest.json")
        payload = {entry["path"]: entry for entry in manifest["payload"]}
        if manifest["payloadCount"] != len(payload):
            problems.append("payloadCount does not match payload records")
        if manifest["payloadBytes"] != sum(entry["bytes"] for entry in manifest["payload"]):
            problems.append("payloadBytes does not match payload records")
        for name, entry in payload.items():
            data = archive.read(name)
            if len(data) != entry["bytes"]:
                problems.append(f"size mismatch for {name}")
            if sha256_bytes(data) != entry["sha256"]:
                problems.append(f"sha256 mismatch for {name}")
        for name in standalone:
            if archive.read(name) != (root / name).read_bytes():
                problems.append(f"standalone copy differs from archive payload: {name}")
    return problems


def main(argv):
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="command", required=True)
    package = sub.add_parser("package")
    package.add_argument("root")
    package.add_argument("output")
    package.add_argument("--verdict", required=True)
    package.add_argument("--implementation-commit", required=True)
    package.add_argument("--phase-start-commit", required=True)
    package.add_argument("--external-artifacts")
    verify = sub.add_parser("verify")
    verify.add_argument("root")
    verify.add_argument("archive")
    verify.add_argument("--standalone", nargs="*", default=[])
    args = parser.parse_args(argv)

    if args.command == "package":
        external = json.loads(Path(args.external_artifacts).read_text()) if args.external_artifacts else None
        manifest = build_manifest(args.root, args.verdict, args.implementation_commit, args.phase_start_commit, external)
        (Path(args.root) / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=False) + "\n")
        manifest_sha = sha256_bytes((Path(args.root) / "manifest.json").read_bytes())
        (Path(args.root) / "manifest.sha256").write_text(f"{manifest_sha}  manifest.json\n")
        write_deterministic_zip(args.root, manifest, args.output)
        print(json.dumps({"payloadCount": manifest["payloadCount"], "payloadBytes": manifest["payloadBytes"],
                          "manifestSha256": manifest_sha}, indent=2))
        return 0
    problems = verify_zip(args.root, args.archive, args.standalone)
    if problems:
        print(json.dumps({"verified": False, "problems": problems}, indent=2))
        return 1
    print(json.dumps({"verified": True, "archive": args.archive}, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
