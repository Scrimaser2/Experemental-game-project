#!/usr/bin/env python3
"""Run the Phase 3A.4a replay in resumable, fingerprinted seed batches."""

from __future__ import annotations

import argparse
import csv
import gzip
import hashlib
import os
import shutil
import subprocess
import sys
from pathlib import Path


CASES = [
    (24301, "27905:28079"), (24301, "26505:26679"), (24301, "25279:25105"),
    (31693, "2896:2720"), (31693, "1504:1328"),
    (229668, "22567:22393"), (229668, "22560:22734"),
    (229668, "22735:22734"), (229668, "22385:22559"),
    (871107, "16760:16936"), (871107, "15360:15536"), (871107, "16768:16944"),
    (285101, "22495:22321"), (285101, "22487:22313"),
]
CONFIG = "cellSize=16000;terrainStep=250;resolution=250;order=canonical,reversed,randomized,isolated;closure=phase3a4a-v1;artifactFormat=streamed-gzip-csv-v1"
SCHEMA = "phase3a4a-resumable-v2"
CHECKPOINT_HEADER = (
    "schema_version,source_revision,worktree_fingerprint,generation_config,seed,transfer_id,"
    "input_fingerprint,completion_status,resume_status,output_fingerprint"
)
REPO = Path(__file__).resolve().parents[2]


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def source_fingerprints() -> tuple[str, str]:
    revision = subprocess.check_output(
        ["git", "rev-parse", "HEAD"], cwd=REPO, text=True
    ).strip()
    tracked = subprocess.check_output(["git", "ls-files", "-z"], cwd=REPO).split(b"\0")
    candidates = []
    for raw in tracked:
        if not raw:
            continue
        rel = raw.decode()
        if (rel.startswith("core/src/main/") or rel.startswith("gradle/") or
                rel in {"build.gradle", "settings.gradle", "gradle.properties", "core/build.gradle"}):
            candidates.append(REPO / rel)
    runner = Path(__file__).resolve()
    if runner not in candidates:
        candidates.append(runner)
    digest = hashlib.sha256()
    for path in sorted(set(candidates)):
        digest.update(str(path.relative_to(REPO)).encode())
        digest.update(b"\0")
        if path.is_file():
            digest.update(path.read_bytes())
        else:
            digest.update(b"<missing>")
        digest.update(b"\0")
    return revision, digest.hexdigest()


def input_fingerprint(revision: str, worktree: str, seed: int, transfer_id: str) -> str:
    payload = f"{SCHEMA}|{revision}|{worktree}|{CONFIG}|{seed}|{transfer_id}"
    return sha256(payload.encode())


def tree_fingerprint(directory: Path) -> str:
    digest = hashlib.sha256()
    files = sorted(path for path in directory.rglob("*") if path.is_file())
    for path in files:
        rel = path.relative_to(directory).as_posix()
        digest.update(rel.encode())
        digest.update(b"\0")
        file_digest = hashlib.sha256()
        with path.open("rb") as stream:
            for block in iter(lambda: stream.read(1024 * 1024), b""):
                file_digest.update(block)
        digest.update(file_digest.digest())
    return digest.hexdigest()


def write_manifest_atomic(path: Path, rows: list[list[str]]) -> None:
    temp = path.with_suffix(path.suffix + ".tmp")
    with temp.open("w", newline="") as stream:
        writer = csv.writer(stream)
        writer.writerow(CHECKPOINT_HEADER.split(","))
        writer.writerows(rows)
        stream.flush()
        os.fsync(stream.fileno())
    os.replace(temp, path)


def read_manifest(path: Path) -> list[list[str]]:
    with path.open(newline="") as stream:
        reader = csv.reader(stream)
        header = next(reader, [])
        if header != CHECKPOINT_HEADER.split(","):
            raise RuntimeError(f"Unsupported checkpoint schema in {path}")
        return list(reader)


def validate_seed_output(directory: Path, expected_transfers: set[str]) -> None:
    checkpoints = directory / "qualification-checkpoints.csv"
    transit = directory / "transit-replay.csv"
    if not checkpoints.is_file() or not transit.is_file():
        raise RuntimeError(f"Seed output is missing required exports: {directory}")
    with checkpoints.open(newline="") as stream:
        checkpoint_rows = list(csv.DictReader(stream))
    if {row["transfer_id"] for row in checkpoint_rows} != expected_transfers:
        raise RuntimeError(f"Seed checkpoint transfer set mismatch: {directory}")
    with transit.open(newline="") as stream:
        transit_rows = list(csv.DictReader(stream))
    actual = {row["transfer_id"] for row in transit_rows}
    if not expected_transfers <= actual:
        raise RuntimeError(f"Transit replay is missing requested transfers: {directory}")


def merge_seed_outputs(seed_dirs: list[Path], destination: Path, checkpoint_rows: list[list[str]]) -> None:
    stage = destination.with_name(destination.name + ".tmp")
    if stage.exists():
        shutil.rmtree(stage)
    stage.mkdir(parents=True)
    csv_names = sorted({p.name for d in seed_dirs for p in d.iterdir()
                        if p.is_file() and (p.name.endswith(".csv") or p.name.endswith(".csv.gz"))
                        and p.name != "qualification-checkpoints.csv"})
    for name in csv_names:
        out_path = stage / name
        wrote_header = False
        writer_header = None
        open_out = gzip.open if name.endswith(".csv.gz") else open
        with open_out(out_path, "wt", newline="", encoding="utf-8") as out_stream:
            writer = csv.writer(out_stream)
            for seed_dir in seed_dirs:
                source = seed_dir / name
                if not source.is_file():
                    continue
                open_in = gzip.open if name.endswith(".csv.gz") else open
                with open_in(source, "rt", newline="", encoding="utf-8") as in_stream:
                    reader = csv.reader(in_stream)
                    header = next(reader, None)
                    if header is None:
                        continue
                    if not wrote_header:
                        writer.writerow(header)
                        wrote_header = True
                        writer_header = header
                    elif header != writer_header:
                        raise RuntimeError(f"CSV schema mismatch while merging {name}")
                    if name == "validation-inventory.csv" and seed_dir != seed_dirs[0]:
                        continue
                    writer.writerows(reader)
            if not wrote_header:
                out_path.unlink(missing_ok=True)
    copied: dict[str, str] = {}
    for seed_dir in seed_dirs:
        for source in sorted(seed_dir.iterdir()):
            if (not source.is_file() or source.name.endswith(".csv") or source.name.endswith(".csv.gz")
                    or source.name == "qualification-checkpoints.csv"):
                continue
            if source.name == "README.md":
                if "README.md" not in copied:
                    shutil.copy2(source, stage / source.name)
                    copied[source.name] = sha256(source.read_bytes())
                continue
            file_hash = sha256(source.read_bytes())
            target_name = source.name
            if target_name in copied and copied[target_name] != file_hash:
                target_name = f"seed-{seed_dir.name.removeprefix('seed-')}-{source.name}"
            shutil.copy2(source, stage / target_name)
            copied[target_name] = file_hash
    with (stage / "qualification-checkpoints.csv").open("w", newline="") as stream:
        writer = csv.writer(stream)
        writer.writerow(CHECKPOINT_HEADER.split(","))
        writer.writerows(checkpoint_rows)
    if destination.exists():
        shutil.rmtree(destination)
    os.replace(stage, destination)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output-root", type=Path, required=True)
    parser.add_argument("--seed", type=int, choices=sorted({seed for seed, _ in CASES}),
                        help="Run or resume one seed batch; omit to process the full selected corpus")
    parser.add_argument("--plan", action="store_true", help="Print seed batches without running Gradle")
    args = parser.parse_args()
    output_root = args.output_root if args.output_root.is_absolute() else REPO / args.output_root
    batches: dict[int, list[str]] = {}
    selected_cases = [case for case in CASES if args.seed is None or case[0] == args.seed]
    for seed, transfer in selected_cases:
        batches.setdefault(seed, []).append(transfer)
    if args.plan:
        for seed, transfers in sorted(batches.items()):
            print(f"{seed}: {','.join(transfers)}")
        return

    output_root.mkdir(parents=True, exist_ok=True)
    manifest_path = output_root / "qualification-checkpoints.csv"
    revision, worktree = source_fingerprints()
    existing_rows = read_manifest(manifest_path) if manifest_path.exists() else []
    rows_by_seed: dict[int, list[list[str]]] = {}
    for row in existing_rows:
        rows_by_seed.setdefault(int(row[4]), []).append(row)
    if existing_rows:
        for row in existing_rows:
            if row[0] != SCHEMA or row[1] != revision or row[2] != worktree or row[3] != CONFIG:
                raise RuntimeError("Checkpoint inputs changed; use a new output root instead of mixing runs")
    elif any(path.name[5:].isdigit() for path in output_root.glob("seed-*") if path.is_dir()):
        raise RuntimeError("Output root contains seed data without a valid checkpoint manifest")

    completed_dirs: dict[int, Path] = {}
    for seed, transfers in sorted(batches.items()):
        seed_dir = output_root / f"seed-{seed}"
        current_rows = rows_by_seed.get(seed, [])
        expected = {f"raster:{transfer}" for transfer in transfers}
        if current_rows:
            recorded_transfers = {row[5] for row in current_rows}
            if recorded_transfers != expected or len(current_rows) != len(expected):
                raise RuntimeError(f"Checkpoint transfer set mismatch for seed {seed}")
            expected_tree_hash = current_rows[0][9]
            if any(row[9] != expected_tree_hash for row in current_rows):
                raise RuntimeError(f"Inconsistent output fingerprints for seed {seed}")
            if not seed_dir.is_dir() or tree_fingerprint(seed_dir) != expected_tree_hash:
                raise RuntimeError(f"Completed seed output changed; refusing unsafe resume: {seed_dir}")
            validate_seed_output(seed_dir, expected)
            completed_dirs[seed] = seed_dir
            continue

        if seed_dir.exists():
            shutil.rmtree(seed_dir)
        staging = output_root / f"seed-{seed}.staging"
        if staging.exists():
            shutil.rmtree(staging)
        staging.mkdir(parents=True)
        filter_arg = ",".join(f"{seed}:{transfer}" for transfer in transfers)
        command = ["./gradlew", ":core:terrainHierarchyPhase3A2bReplay", "-PcompressedResearchArtifacts=true",
                   f"-PresearchArgs={staging.relative_to(REPO).as_posix()} {filter_arg}"]
        log_path = output_root / f"seed-{seed}.gradle.log"
        with log_path.open("wb") as log:
            completed = subprocess.run(command, cwd=REPO, stdout=log, stderr=subprocess.STDOUT)
        if completed.returncode != 0:
            raise RuntimeError(f"Gradle replay failed for seed {seed}; see {log_path}")
        validate_seed_output(staging, expected)
        os.replace(staging, seed_dir)
        output_hash = tree_fingerprint(seed_dir)
        seed_rows = [[SCHEMA, revision, worktree, CONFIG, str(seed), transfer_id,
                      input_fingerprint(revision, worktree, seed, transfer_id),
                      "SEED_BATCH_EXPORTS_COMPLETED", "SAFE_RESUME_AT_SEED_BOUNDARY", output_hash]
                     for transfer_id in sorted(expected)]
        rows_by_seed[seed] = seed_rows
        existing_rows = [row for value in sorted(rows_by_seed) for row in rows_by_seed[value]]
        write_manifest_atomic(manifest_path, existing_rows)
        completed_dirs[seed] = seed_dir

    for seed, rows in rows_by_seed.items():
        if seed in completed_dirs:
            continue
        seed_dir = output_root / f"seed-{seed}"
        if seed_dir.is_dir():
            validate_seed_output(seed_dir, {row[5] for row in rows})
            if tree_fingerprint(seed_dir) != rows[0][9]:
                raise RuntimeError(f"Completed seed output changed; refusing unsafe merge: {seed_dir}")
            completed_dirs[seed] = seed_dir
    all_rows = [row for seed in sorted(rows_by_seed) for row in rows_by_seed[seed]]
    merged = output_root / "artifacts"
    merge_seed_outputs([completed_dirs[seed] for seed in sorted(completed_dirs)], merged, all_rows)
    complete = len(all_rows) == len(CASES) and len(completed_dirs) == len(batches_by_seed := {seed for seed, _ in CASES})
    marker = output_root / ("RUN_COMPLETE" if complete else "RUN_PARTIAL")
    (output_root / ("RUN_PARTIAL" if complete else "RUN_COMPLETE")).unlink(missing_ok=True)
    marker.write_text(
        f"{SCHEMA}\nsource_revision={revision}\nworktree_fingerprint={worktree}\n"
        f"generation_config={CONFIG}\ntransfer_exports={len(all_rows)}\ncompleted_seed_batches={len(completed_dirs)}\n"
    )
    print(f"{'Completed' if complete else 'Checkpointed'} {len(all_rows)} transfer exports across {len(completed_dirs)} resumable seed batches.")
    print(f"Artifacts: {merged}")
    print(f"Checkpoints: {manifest_path}")


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(f"qualification runner: {error}", file=sys.stderr)
        raise
