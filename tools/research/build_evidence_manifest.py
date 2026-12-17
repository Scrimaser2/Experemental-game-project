#!/usr/bin/env python3
"""Build and verify the evidence archive manifest for a report directory.

Usage:
  build_evidence_manifest.py --report-dir DIR --implementation-commit SHA \
      [--external-inventory FILE.json] [--write]

Lists every payload file (relative POSIX path), byte size and SHA-256, sorts by path,
rejects duplicates and path traversal, writes manifest.json (optionally) and prints a JSON
summary. Verification mode: --verify MANIFEST.json checks the directory against a manifest.
"""
import argparse
import hashlib
import json
import sys
from pathlib import Path


def payload_files(report_dir: Path):
    files = []
    for path in sorted(report_dir.rglob("*")):
        rel = path.relative_to(report_dir).as_posix()
        if path.is_symlink():
            raise SystemExit(f"symlink not allowed in evidence: {rel}")
        if ".." in Path(rel).parts:
            raise SystemExit(f"path traversal in evidence: {rel}")
        if not path.is_file():
            continue
        if rel in ("manifest.json", "manifest.sha256"):
            continue
        data = path.read_bytes()
        files.append({"path": rel, "bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()})
    seen = set()
    for entry in files:
        if entry["path"] in seen:
            raise SystemExit(f"duplicate manifest entry: {entry['path']}")
        seen.add(entry["path"])
    return files


def main(argv=None):
    parser = argparse.ArgumentParser()
    parser.add_argument("--report-dir", required=True)
    parser.add_argument("--implementation-commit")
    parser.add_argument("--external-inventory")
    parser.add_argument("--write", action="store_true")
    parser.add_argument("--verify")
    parser.add_argument("--verdict")
    args = parser.parse_args(argv)
    report_dir = Path(args.report_dir)
    if args.verify:
        manifest = json.loads(Path(args.verify).read_text())
        expected = {e["path"]: e for e in manifest["payload"]}
        actual = {e["path"]: e for e in payload_files(report_dir)}
        missing = sorted(set(expected) - set(actual))
        extra = sorted(set(actual) - set(expected))
        bad = [p for p in set(expected) & set(actual)
               if expected[p]["sha256"] != actual[p]["sha256"] or expected[p]["bytes"] != actual[p]["bytes"]]
        print(json.dumps({"missing": missing, "unexpected": extra, "hash_or_size_mismatch": sorted(bad)}, indent=2))
        return 0 if not (missing or extra or bad) else 1
    payload = payload_files(report_dir)
    manifest = {
        "schemaVersion": 1,
        "verdict": args.verdict or "PHASE_3B4A541_TERRAIN_RESEARCH_CLOSURE_PARTIALLY_ACCEPTED",
        "implementationCommit": args.implementation_commit,
        "payloadCount": len(payload),
        "payloadBytes": sum(e["bytes"] for e in payload),
        "payload": payload,
    }
    if args.external_inventory:
        manifest["externalArtifacts"] = json.loads(Path(args.external_inventory).read_text())
    if args.write:
        (report_dir / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=False) + "\n")
        digest = hashlib.sha256((report_dir / "manifest.json").read_bytes()).hexdigest()
        (report_dir / "manifest.sha256").write_text(f"{digest}  manifest.json\n")
    print(json.dumps({k: manifest[k] for k in ("verdict", "implementationCommit", "payloadCount", "payloadBytes")}, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
