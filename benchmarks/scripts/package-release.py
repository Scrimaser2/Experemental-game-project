#!/usr/bin/env python3
"""Freeze a direct-JVM release with explicit runtime and payload identities."""
from __future__ import annotations

import argparse
import datetime as dt
import json
from pathlib import Path
import tarfile

from benchmark_protocol import REVISIONS, sha256_file, validate_manifest, validate_payload_checksums, validate_result_archive

CORRETTO_SHA256 = "0370c1b48048e55619eff9beace91077da9ece35d4a57d0c5513cd546341c09c"
JDK_ARCHIVE = "runtime/amazon-corretto-23.0.2.7.1-linux-x64.tar.gz"
RESEARCH_EXPORT_BUDGET_BYTES = 67_108_864


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--stage", type=Path, required=True)
    parser.add_argument("--release-id", required=True)
    parser.add_argument("--platform", choices=("linux/amd64",), required=True)
    args = parser.parse_args()
    stage = args.stage.resolve(strict=True)
    if (stage / "manifest.json").exists():
        raise SystemExit(f"release stage is already frozen: {stage}")
    jdk = stage / JDK_ARCHIVE
    if not jdk.is_file() or sha256_file(jdk) != CORRETTO_SHA256:
        raise SystemExit("target-native Corretto 23.0.2 archive is missing or its upstream SHA-256 differs")
    for role, revision in REVISIONS.items():
        identity = json.loads((stage / "revisions" / role / "revision.json").read_text())
        if identity.get("revision") != revision or identity.get("jdk_vendor") != "Amazon Corretto":
            raise SystemExit(f"incorrect local class or runtime identity for revision {role}")
    payloads = {
        path.relative_to(stage).as_posix(): sha256_file(path)
        for path in sorted(stage.rglob("*")) if path.is_file() and path.name not in {"manifest.json", "manifest.sha256", "payloads.sha256"}
    }
    (stage / "payloads.sha256").write_text("".join(f"{digest}  {path}\n" for path, digest in sorted(payloads.items())))
    payloads["payloads.sha256"] = sha256_file(stage / "payloads.sha256")
    harness = json.loads((stage / "revisions/C/revision.json").read_text())["harness_sha256"]
    manifest = {
        "schema_version": 1,
        "release_id": args.release_id,
        "created_utc": dt.datetime.now(dt.timezone.utc).isoformat(timespec="seconds"),
        "platform": args.platform,
        "execution_mode": "direct-jvm",
        "revisions": REVISIONS,
        "runtime": {
            "jdk_distribution": "Amazon Corretto",
            "jdk_version": "23.0.2",
            "jdk_archive": JDK_ARCHIVE,
            "jdk_sha256": CORRETTO_SHA256,
            "jvm_options": ["-Xms512m", "-Xmx2g", "-XX:+UseG1GC", "-XX:ActiveProcessorCount=6"],
            "research_export_mode": "FULL",
            "research_export_budget_bytes": RESEARCH_EXPORT_BUDGET_BYTES,
        },
        "execution_policy": {
            "cpuset_cpus": "0-5",
            "network_isolation": "none",
            "memory_limit_bytes": None,
            "user": "root (connection account; no remote account changes)",
            "container": "none",
            "cpu_bandwidth_quota": "inherited host cgroup only",
        },
        "harness_sha256": harness,
        "payloads": payloads,
    }
    (stage / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    (stage / "manifest.sha256").write_text(f"{sha256_file(stage / 'manifest.json')}  manifest.json\n")
    validate_manifest(stage, manifest, args.platform)
    validate_payload_checksums(stage, require_complete=True)
    archive = stage.parent / f"{args.release_id}.tar.gz"
    if archive.exists(): raise SystemExit(f"refusing to overwrite release archive: {archive}")
    partial = archive.with_suffix(archive.suffix + ".partial")
    with tarfile.open(partial, "w:gz", compresslevel=6) as output:
        output.add(stage, arcname=args.release_id, recursive=True)
    partial.replace(archive)
    validate_result_archive(archive)
    sidecar = archive.with_name(archive.name + ".sha256")
    sidecar.write_text(f"{sha256_file(archive)}  {archive.name}\n")
    print(f"archive={archive}\nsha256={sha256_file(archive)}\nmanifest_sha256={sha256_file(stage / 'manifest.json')}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
