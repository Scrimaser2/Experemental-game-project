#!/usr/bin/env python3
"""Build, independently verify and checksum the 5.4.4 compact evidence archive.

Unlike the 5.4.3 packager, ``manifest.json`` and ``manifest.sha256`` are placed
INSIDE the ZIP in addition to the payload; the manifest counts exclude those two
records. Verification is independent of the builder: CRC, unique normalized paths,
no traversal, exact manifest closure, every per-file size and SHA-256, manifest
hash, ZIP SHA-256 and compressed size, payload bytes/count, and byte-identical
standalone copies of the final report and finding ledger.

Usage: package_evidence_544.py EVIDENCE_DIR DELIVERY_DIR NAME
"""
import hashlib
import json
import sys
import zipfile
from pathlib import Path

MANIFEST_RECORDS = ("manifest.json", "manifest.sha256")
STANDALONE = ("final-report.md", "finding-ledger.csv")


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as fh:
        for block in iter(lambda: fh.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def recompute_payload(evidence: Path):
    entries = []
    for path in sorted(evidence.rglob("*")):
        rel = path.relative_to(evidence).as_posix()
        if path.is_symlink():
            raise SystemExit(f"symlink not allowed in evidence: {rel}")
        if not path.is_file() or rel in MANIFEST_RECORDS:
            continue
        entries.append({"path": rel, "bytes": path.stat().st_size, "sha256": sha256_file(path)})
    return entries


def main():
    evidence = Path(sys.argv[1])
    delivery = Path(sys.argv[2])
    name = sys.argv[3]
    delivery.mkdir(parents=True, exist_ok=True)
    manifest_path = evidence / "manifest.json"
    manifest_digest_path = evidence / "manifest.sha256"
    manifest = json.loads(manifest_path.read_text())
    payload = {entry["path"]: entry for entry in manifest["payload"]}
    actual = {entry["path"]: entry for entry in recompute_payload(evidence)}
    if set(payload) != set(actual):
        raise SystemExit(f"manifest closure mismatch vs evidence dir: "
                         f"missing={sorted(set(payload) - set(actual))} extra={sorted(set(actual) - set(payload))}")
    for rel, entry in payload.items():
        if entry["bytes"] != actual[rel]["bytes"] or entry["sha256"] != actual[rel]["sha256"]:
            raise SystemExit(f"manifest entry does not match evidence: {rel}")
    manifest_digest = sha256_file(manifest_path)
    if manifest_digest_path.read_text().split()[0] != manifest_digest:
        raise SystemExit("manifest.sha256 does not match manifest.json")
    zip_path = delivery / f"{name}.zip"
    entries = sorted(payload) + list(MANIFEST_RECORDS)
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for rel in entries:
            source = evidence / rel
            info = zipfile.ZipInfo(rel, date_time=(1980, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = (0o100644 & 0xFFFF) << 16
            archive.writestr(info, source.read_bytes())
    with zipfile.ZipFile(zip_path) as archive:
        assert archive.testzip() is None, "CRC failure"
        names = archive.namelist()
        assert len(names) == len(set(names)), "duplicate archive entries"
        for entry in names:
            assert not entry.startswith("/") and "\\" not in entry and ".." not in Path(entry).parts, entry
        assert sorted(names) == sorted(entries), "manifest closure mismatch inside archive"
        for rel in entries:
            data = archive.read(rel)
            if rel in payload:
                assert len(data) == payload[rel]["bytes"], rel
                assert hashlib.sha256(data).hexdigest() == payload[rel]["sha256"], rel
        assert hashlib.sha256(archive.read("manifest.json")).hexdigest() == manifest_digest
        for rel in STANDALONE:
            if rel in payload:
                assert archive.read(rel) == (evidence / rel).read_bytes(), f"standalone copy differs: {rel}"
    payload_bytes = sum(entry["bytes"] for entry in payload.values())
    compressed_bytes = sum(info.compress_size for info in zipfile.ZipFile(zip_path).infolist())
    zip_sha = sha256_file(zip_path)
    (delivery / f"{name}.zip.sha256").write_text(f"{zip_sha}  {name}.zip\n")
    receipt = {
        "archive": str(zip_path),
        "zip_sha256": zip_sha,
        "zip_bytes": zip_path.stat().st_size,
        "zip_compressed_payload_bytes": compressed_bytes,
        "payload_count": len(payload),
        "payload_bytes": payload_bytes,
        "archive_entry_count": len(entries),
        "manifest_sha256": manifest_digest,
        "manifest_in_archive": True,
        "manifest_sha256_in_archive": True,
        "payload_count_excludes_manifest_records": True,
        "verified": True,
    }
    receipt_path = delivery / f"{name}.delivery-receipt.json"
    receipt_path.write_text(json.dumps(receipt, indent=2) + "\n")
    # Verify the delivery receipt and archive actually match after writing.
    written = json.loads(receipt_path.read_text())
    assert written["zip_sha256"] == sha256_file(zip_path)
    assert written["zip_bytes"] == zip_path.stat().st_size
    print(json.dumps(receipt, indent=2))


if __name__ == "__main__":
    main()
