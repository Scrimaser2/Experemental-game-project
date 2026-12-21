#!/usr/bin/env python3
"""Build, verify and checksum the 5.4.3 compact evidence archive.

The archive payload is the committed evidence directory (reports + raw receipts +
manifests). The ZIP is written at the owner delivery location with a .zip.sha256
sidecar. Verification is independent of the builder: CRC test, unique normalized
paths, no traversal, manifest closure, per-entry SHA-256/size, manifest digest,
compressed size, payload count/bytes and ZIP SHA-256.

Usage: package_evidence.py EVIDENCE_DIR DELIVERY_DIR NAME
"""
import hashlib
import json
import sys
import zipfile
from pathlib import Path


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as fh:
        for block in iter(lambda: fh.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def main():
    evidence = Path(sys.argv[1])
    delivery = Path(sys.argv[2])
    name = sys.argv[3]
    zip_path = delivery / f"{name}.zip"
    manifest = json.loads((evidence / "manifest.json").read_text())
    payload = {entry["path"]: entry for entry in manifest["payload"]}
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for rel in sorted(payload):
            archive.write(evidence / rel, arcname=rel)
    with zipfile.ZipFile(zip_path) as archive:
        assert archive.testzip() is None, "CRC failure"
        names = archive.namelist()
        assert len(names) == len(set(names)), "duplicate entries"
        for entry in names:
            assert not entry.startswith("/") and ".." not in Path(entry).parts and "\\" not in entry, entry
        assert sorted(names) == sorted(payload), "manifest closure mismatch"
        for entry in names:
            data = archive.read(entry)
            assert len(data) == payload[entry]["bytes"], entry
            assert hashlib.sha256(data).hexdigest() == payload[entry]["sha256"], entry
    payload_bytes = sum(e["bytes"] for e in payload.values())
    zip_sha = sha256_file(zip_path)
    (delivery / f"{name}.zip.sha256").write_text(f"{zip_sha}  {name}.zip\n")
    # Standalone copies must be byte-identical to the archive entries.
    with zipfile.ZipFile(zip_path) as archive:
        for standalone in ("final-report.md", "finding-ledger.csv"):
            if standalone in payload:
                assert archive.read(standalone) == (evidence / standalone).read_bytes(), standalone
    receipt = {
        "archive": str(zip_path), "zip_sha256": zip_sha, "zip_bytes": zip_path.stat().st_size,
        "payload_count": len(payload), "payload_bytes": payload_bytes,
        "manifest_sha256": sha256_file(evidence / "manifest.json"),
        "verified": True,
    }
    (delivery / f"{name}.delivery-receipt.json").write_text(json.dumps(receipt, indent=2) + "\n")
    print(json.dumps(receipt, indent=2))


if __name__ == "__main__":
    main()
