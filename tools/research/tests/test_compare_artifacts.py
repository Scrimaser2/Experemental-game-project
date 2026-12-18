#!/usr/bin/env python3
"""Executable sensitivity controls CMP01-CMP16 for tools/research/compare_artifacts.py.

Run: python3 -m unittest discover -s tools/research/tests -v
"""
import gzip
import io
import json
import struct
import subprocess
import sys
import tempfile
import unittest
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
COMPARATOR = ROOT / "tools" / "research" / "compare_artifacts.py"

POLICY = {
    "files": [
        {"pattern": "**/*.csv", "type": "csv", "volatile_columns": ["elapsed_ms"]},
        {"pattern": "**/*.csv.gz", "type": "gzip", "inner": "csv"},
        {"pattern": "**/*.json", "type": "json"},
        {"pattern": "**/*.md", "type": "text"},
        {"pattern": "**/*.properties", "type": "properties"},
        {"pattern": "**/*.png", "type": "png"},
    ],
    "volatile_json_paths": ["implementation.gitCommit", "implementation.built_at"],
    "volatile_text_patterns": [r"^Generated at:.*$"],
    "volatile_property_keys": ["benchmark_pid", "jvm_start_epoch_ms"],
}


def encode_png(width, height, rgba):
    def chunk(kind, data):
        crc = zlib.crc32(kind + data) & 0xFFFFFFFF
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", crc)
    raw = b""
    for y in range(height):
        raw += b"\x00" + bytes(rgba[y * width * 4:(y + 1) * width * 4])
    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw))
    png += chunk(b"IEND", b"")
    return png


def gzip_bytes(text):
    buf = io.BytesIO()
    with gzip.GzipFile(fileobj=buf, mode="wb", mtime=0) as fh:
        fh.write(text.encode())
    return buf.getvalue()


def base_tree():
    return {
        "data.csv": "id,value,elapsed_ms\n1,10,100\n2,-0.0,200\n3,,300\n",
        "data.csv.gz": gzip_bytes("id,value\n1,10\n2,20\n"),
        "manifest.json": '{"schema":1,"implementation":{"gitCommit":"abc","built_at":"t1"},"score":1.50}\n',
        "report.md": "# Report\nGenerated at: 2026-01-01\nScore: 42\n",
        "runtime.properties": "status=OK\nbenchmark_pid=111\njvm_start_epoch_ms=5\n",
        "img.png": encode_png(2, 1, bytes([255, 0, 0, 255, 0, 255, 0, 128])),
    }


REF_REV = "c948725a517ba3476d31c5811de8da7b3aa8bfa8"
CAND_REV = "ecc5450edcc535036b8da28114f05ba15a59538d"
LEGACY_FP = "a" * 64
CHECKPOINT_H = "schema_version,source_revision,dirty_worktree_fingerprint,input_fingerprint\n"


def canonical_digest(files):
    digest = __import__("hashlib").sha256()
    for entry in sorted(files, key=lambda e: e["path"].encode("utf-8")):
        digest.update(entry["path"].encode("utf-8"))
        digest.update(b"\x00")
        digest.update(str(entry["size"]).encode("ascii"))
        digest.update(b"\x00")
        digest.update(bytes.fromhex(entry["sha256"]))
        digest.update(b"\n")
    return digest.hexdigest()


def sidecar_json(commit, tree, clean=True, files=None, manifest=None):
    files = files if files is not None else [{"path": "core/ReplayDriver.kt", "size": 3, "sha256": "b" * 64}]
    obj = {
        "schema": "replay-source-identity-v2", "schema_version": 2, "commit": commit, "tree": tree,
        "clean": clean, "source_identity_status": "CLEAN_VERIFIED" if clean else "DIRTY",
        "source_scope": "git-tracked-all-v1", "source_manifest_sha256": manifest or canonical_digest(files),
        "file_count": len(files), "files": files, "legacy_dirty_worktree_fingerprint": LEGACY_FP,
    }
    return json.dumps(obj, sort_keys=True) + "\n"


def replay_policy():
    path = ROOT / "tools" / "research" / "policies" / "terrain-hierarchy-phase3a2b-replay.json"
    return json.loads(path.read_text(encoding="utf-8"))


def expected_args(ref=REF_REV, cand=CAND_REV, ref_tree="1" * 40, cand_tree="2" * 40,
                  ref_manifest=None, cand_manifest=None):
    args = ["--expected-reference-revision", ref, "--expected-candidate-revision", cand,
            "--expected-reference-tree", ref_tree, "--expected-candidate-tree", cand_tree]
    if ref_manifest:
        args += ["--expected-reference-source-manifest-sha256", ref_manifest]
    if cand_manifest:
        args += ["--expected-candidate-source-manifest-sha256", cand_manifest]
    return args


class ComparatorControls(unittest.TestCase):
    def run_compare(self, ref_files, cand_files, policy=None, extra=()):
        tmp = Path(tempfile.mkdtemp(prefix="cmp-test-"))
        for side, files in (("ref", ref_files), ("cand", cand_files)):
            root = tmp / side
            root.mkdir(parents=True)
            for rel, content in files.items():
                target = root / rel
                target.parent.mkdir(parents=True, exist_ok=True)
                if isinstance(content, bytes):
                    target.write_bytes(content)
                else:
                    target.write_text(content, encoding="utf-8")
        policy_path = tmp / "policy.json"
        policy_path.write_text(json.dumps(policy or POLICY), encoding="utf-8")
        proc = subprocess.run(
            [sys.executable, str(COMPARATOR), "--reference", str(tmp / "ref"),
             "--candidate", str(tmp / "cand"), "--policy", str(policy_path), *extra],
            capture_output=True, text=True)
        return proc.returncode, proc.stdout + proc.stderr

    def mutated(self, files, rel, content):
        copy = dict(files)
        copy[rel] = content
        return copy

    def assert_rejected(self, ref, cand, needle):
        code, out = self.run_compare(ref, cand)
        self.assertNotEqual(code, 0, out)
        self.assertIn(needle, out)

    # CMP01 identical tree accepted incl. gzip + png (different gzip mtime tolerated, decompressed compared)
    def test_cmp01_identical_accepted(self):
        ref = base_tree()
        cand = dict(ref)
        buf = io.BytesIO()
        with gzip.GzipFile(fileobj=buf, mode="wb", mtime=123456) as fh:
            fh.write(b"id,value\n1,10\n2,20\n")
        cand["data.csv.gz"] = buf.getvalue()  # different gzip metadata, same decompressed data
        code, out = self.run_compare(ref, cand)
        self.assertEqual(code, 0, out)

    def test_cmp02_numeric_token_changed(self):
        ref = base_tree()
        cand = self.mutated(ref, "data.csv", ref["data.csv"].replace(",10,", ",11,"))
        self.assert_rejected(ref, cand, "data.csv")

    def test_cmp03a_row_removed(self):
        ref = base_tree()
        cand = self.mutated(ref, "data.csv", "id,value,elapsed_ms\n1,10,100\n2,-0.0,200\n")
        self.assert_rejected(ref, cand, "row count")

    def test_cmp03b_unexpected_row_added(self):
        ref = base_tree()
        cand = self.mutated(ref, "data.csv", ref["data.csv"] + "4,40,400\n")
        self.assert_rejected(ref, cand, "row count")

    def test_cmp04_row_order_changed(self):
        ref = base_tree()
        cand = self.mutated(ref, "data.csv", "id,value,elapsed_ms\n2,-0.0,200\n1,10,100\n3,,300\n")
        self.assert_rejected(ref, cand, "data.csv")

    def test_cmp05_duplicate_key_row_changes_count(self):
        ref = base_tree()
        cand = self.mutated(ref, "data.csv", ref["data.csv"] + "1,10,100\n")
        self.assert_rejected(ref, cand, "row count")

    def test_cmp06_blank_null_zero_signed_zero(self):
        ref = base_tree()
        cand = self.mutated(ref, "data.csv", ref["data.csv"].replace("2,-0.0,", "2,0.0,").replace("3,,", "3,0,"))
        self.assert_rejected(ref, cand, "data.csv")

    def test_cmp07_header_and_schema_changed(self):
        ref = base_tree()
        cand = self.mutated(ref, "data.csv", ref["data.csv"].replace("id,value", "value,id", 1))
        self.assert_rejected(ref, cand, "header")
        cand2 = self.mutated(ref, "manifest.json", ref["manifest.json"].replace('"schema":1', '"schema":2'))
        self.assert_rejected(ref, cand2, "manifest.json")

    def test_cmp08_failure_status_changed_to_pass(self):
        ref = base_tree(); ref["runtime.properties"] = "status=UNSATISFIED_CONSTRAINTS\nbenchmark_pid=111\njvm_start_epoch_ms=5\n"
        cand = dict(ref); cand["runtime.properties"] = "status=PASS\nbenchmark_pid=111\njvm_start_epoch_ms=5\n"
        self.assert_rejected(ref, cand, "runtime.properties")

    def test_cmp09_missing_and_unexpected_artifact(self):
        ref = base_tree()
        cand = dict(ref); del cand["report.md"]
        self.assert_rejected(ref, cand, "missing in candidate")
        cand2 = dict(ref); cand2["extra.csv"] = "a\n1\n"
        self.assert_rejected(ref, cand2, "unexpected in candidate")

    def test_cmp10_corrupt_gzip_and_missing_decompressed_row(self):
        ref = base_tree()
        cand = self.mutated(ref, "data.csv.gz", ref["data.csv.gz"][:20])
        self.assert_rejected(ref, cand, "data.csv.gz")
        cand2 = self.mutated(ref, "data.csv.gz", gzip_bytes("id,value\n1,10\n"))
        self.assert_rejected(ref, cand2, "data.csv.gz")

    def test_cmp11_pixel_alpha_and_dimension(self):
        ref = base_tree()
        cand = self.mutated(ref, "img.png", encode_png(2, 1, bytes([255, 0, 0, 255, 0, 255, 0, 127])))
        self.assert_rejected(ref, cand, "pixel")
        cand2 = self.mutated(ref, "img.png", encode_png(1, 1, bytes([255, 0, 0, 255])))
        self.assert_rejected(ref, cand2, "dimension")

    def test_cmp12_json_duplicate_key_and_unknown_field(self):
        ref = base_tree()
        cand = self.mutated(ref, "manifest.json", '{"schema":1,"schema":1,"implementation":{"gitCommit":"abc","built_at":"t1"},"score":1.50}\n')
        self.assert_rejected(ref, cand, "duplicate")
        cand2 = self.mutated(ref, "manifest.json", '{"schema":1,"implementation":{"gitCommit":"abc","built_at":"t1"},"score":1.50,"extra":1}\n')
        self.assert_rejected(ref, cand2, "manifest.json")

    def test_cmp13_invalid_policy_and_empty_tree(self):
        ref = base_tree()
        code, out = self.run_compare(ref, ref, policy={"files": []})
        self.assertEqual(code, 2, out)
        code, out = self.run_compare({}, {})
        self.assertEqual(code, 2, out)
        bad_policy = dict(POLICY); bad_policy["files"] = [{"pattern": "**/*.csv", "type": "nope"}]
        cand = self.mutated(ref, "manifest.json", "{}")
        code, out = self.run_compare(ref, cand, policy=bad_policy)
        self.assertNotEqual(code, 0, out)

    def test_cmp14_volatile_change_accepted_omitted_rejected(self):
        ref = base_tree()
        cand = self.mutated(ref, "data.csv", ref["data.csv"].replace(",100\n", ",999\n"))
        code, out = self.run_compare(ref, cand)
        self.assertEqual(code, 0, out)
        cand2 = self.mutated(ref, "data.csv", ref["data.csv"].replace(",100\n", ",NOT_A_NUMBER\n"))
        self.assert_rejected(ref, cand2, "data.csv")
        cand3 = self.mutated(ref, "runtime.properties", "status=OK\njvm_start_epoch_ms=5\n")
        self.assert_rejected(ref, cand3, "runtime.properties")  # omitted volatile field: presence contract kept via key-set? volatile removed both sides -> values differ not checked; key absence on one side must still matter
        cand4 = self.mutated(ref, "manifest.json", '{"schema":1,"implementation":{"built_at":"t1"},"score":1.50}\n')
        self.assert_rejected(ref, cand4, "manifest.json")

    def test_cmp15_deterministic_metric_in_mixed_text(self):
        ref = base_tree()
        cand = self.mutated(ref, "report.md", ref["report.md"].replace("Score: 42", "Score: 43"))
        self.assert_rejected(ref, cand, "report.md")
        cand2 = self.mutated(ref, "report.md", ref["report.md"].replace("2026-01-01", "2027-05-05"))
        code, out = self.run_compare(ref, cand2)
        self.assertEqual(code, 0, out)

    def test_cmp16_wrong_revision_provenance(self):
        # gitCommit is volatile (may differ legitimately), but implementationHash-equivalent strict field must match.
        ref = base_tree()
        ref["manifest.json"] = '{"schema":1,"implementation":{"gitCommit":"abc","built_at":"t1","hash":"deadbeef"},"score":1.50}\n'
        cand = dict(ref)
        cand["manifest.json"] = ref["manifest.json"].replace("deadbeef", "cafef00d")
        self.assert_rejected(ref, cand, "manifest.json")
        cand2 = dict(ref)
        cand2["manifest.json"] = ref["manifest.json"].replace('"abc"', '"xyz"')  # volatile revision itself accepted
        code, out = self.run_compare(ref, cand2)
        self.assertEqual(code, 0, out)

    # --- AUD-542-02 probes (C-AUD-01..08) and provenance admission (CMP17+) ---

    def valid_replay_trees(self):
        cand_files = [{"path": "core/ReplayDriver.kt", "size": 3, "sha256": "b" * 64}]
        ref = {"qualification-checkpoints.csv": CHECKPOINT_H + f"1,{REF_REV},{LEGACY_FP},inputfp\n"}
        cand = {"qualification-checkpoints.csv": CHECKPOINT_H + f"1,{CAND_REV},{LEGACY_FP},inputfp\n",
                "replay-source-identity.json": sidecar_json(CAND_REV, "2" * 40, files=cand_files)}
        return ref, cand, canonical_digest(cand_files)

    def test_cmp17_positive_distinct_provenance_accepted(self):
        ref, cand, cand_manifest = self.valid_replay_trees()
        code, out = self.run_compare(ref, cand, policy=replay_policy(),
                                     extra=expected_args(cand_manifest=cand_manifest))
        self.assertEqual(code, 0, out)

    def test_cmp18_aud_probes_rejected_with_reason(self):
        # C-AUD-01/02/03 toys under the replay policy: invalid digest / forged / unknown.
        ref, cand, man = self.valid_replay_trees()
        toy_ref = {"qualification-checkpoints.csv": CHECKPOINT_H + f"1,{REF_REV},abc,def\n"}
        code, out = self.run_compare(toy_ref, cand, policy=replay_policy(), extra=expected_args(cand_manifest=man))
        self.assertEqual(code, 2, out); self.assertIn("not a SHA-256", out)
        forged = {"qualification-checkpoints.csv": CHECKPOINT_H + f"1,FORGED,{LEGACY_FP},inputfp\n"}
        code, out = self.run_compare(forged, forged, policy=replay_policy(), extra=expected_args())
        self.assertEqual(code, 2, out); self.assertIn("!= expected", out)
        unknown = {"qualification-checkpoints.csv": CHECKPOINT_H + f"1,UNKNOWN_REVISION,{LEGACY_FP},inputfp\n"}
        code, out = self.run_compare(unknown, unknown, policy=replay_policy(), extra=expected_args())
        self.assertEqual(code, 2, out); self.assertIn("!= expected", out)
        # C-AUD-04 malformed width identical on both sides.
        bad_width = {"transit-replay.csv": "seed,region,status\n1,0\n"}
        code, out = self.run_compare(bad_width, bad_width, policy=replay_policy(), extra=expected_args())
        self.assertNotEqual(code, 0, out); self.assertIn("fields", out)
        # C-AUD-05 malformed typed telemetry identical on both sides.
        fake = "stage,elapsed_ms,heap_used_bytes\na,FAKE,0\n"
        code, out = self.run_compare({"phase-performance.csv": fake}, {"phase-performance.csv": fake},
                                     policy=replay_policy(), extra=expected_args())
        self.assertNotEqual(code, 0, out); self.assertIn("FAKE", out)
        # C-AUD-08 deterministic change (regression guard).
        code, out = self.run_compare({"transit-replay.csv": "seed,status\n1,PASS\n"},
                                     {"transit-replay.csv": "seed,status\n1,FAIL\n"},
                                     policy=replay_policy(), extra=expected_args())
        self.assertEqual(code, 1, out); self.assertIn("mismatch", out)

    def test_cmp19_aud06_values_only_filter(self):
        policy = {"files": [{"pattern": "**/*.csv", "type": "csv", "volatile_columns": ["value"],
                             "volatile_row_filter": {"column": "stage", "values": ["timing"]}}]}
        timing_ref = {"test.csv": "stage,value\ntiming,1\nscience,1\n"}
        timing_cand = {"test.csv": "stage,value\ntiming,999\nscience,1\n"}
        code, out = self.run_compare(timing_ref, timing_cand, policy=policy)
        self.assertEqual(code, 0, out)
        science_cand = {"test.csv": "stage,value\ntiming,1\nscience,999\n"}
        code, out = self.run_compare({"test.csv": "stage,value\nscience,1\n"},
                                     {"test.csv": "stage,value\nscience,999\n"}, policy=policy)
        self.assertNotEqual(code, 0, out); self.assertIn("mismatch", out)
        # Classifier changed on candidate side only: row must not become volatile.
        moved = {"test.csv": "stage,value\ntiming,999\n"}
        code, out = self.run_compare({"test.csv": "stage,value\nscience,1\n"}, moved, policy=policy)
        self.assertNotEqual(code, 0, out)

    def test_cmp20_aud07_unknown_policy_key_and_duplicate_policy_key(self):
        policy = {"files": [{"pattern": "**/*.csv", "type": "csv", "unrecognized_option": True}]}
        code, out = self.run_compare({"a.csv": "x\n1\n"}, {"a.csv": "x\n1\n"}, policy=policy)
        self.assertEqual(code, 2, out); self.assertIn("unknown keys", out)
        policy2 = {"files": [{"pattern": "**/*.csv", "type": "csv"}], "surprise": []}
        code, out = self.run_compare({"a.csv": "x\n1\n"}, {"a.csv": "x\n1\n"}, policy=policy2)
        self.assertEqual(code, 2, out); self.assertIn("unknown top-level", out)
        # Duplicate JSON key in the policy document itself.
        with tempfile.TemporaryDirectory() as td:
            td = Path(td)
            for side in ("ref", "cand"):
                (td / side).mkdir(); (td / side / "a.csv").write_text("x\n1\n")
            pol = td / "policy.json"
            pol.write_text('{"files":[{"pattern":"**/*.csv","type":"csv"}],"files":[]}\n')
            proc = subprocess.run([sys.executable, str(COMPARATOR), "--reference", str(td / "ref"),
                                   "--candidate", str(td / "cand"), "--policy", str(pol)],
                                  capture_output=True, text=True)
            self.assertEqual(proc.returncode, 2, proc.stdout + proc.stderr)
            self.assertIn("duplicate", proc.stderr)

    def test_cmp21_swapped_expected_and_missing_sidecar_and_forged_manifest(self):
        ref, cand, man = self.valid_replay_trees()
        code, out = self.run_compare(ref, cand, policy=replay_policy(),
                                     extra=expected_args(ref=CAND_REV, cand=REF_REV, cand_manifest=man))
        self.assertNotEqual(code, 0, out)
        cand_no_sidecar = {"qualification-checkpoints.csv": cand["qualification-checkpoints.csv"]}
        code, out = self.run_compare(ref, cand_no_sidecar, policy=replay_policy(), extra=expected_args())
        self.assertEqual(code, 2, out); self.assertIn("sidecar", out)
        # Correct-looking candidate revision but sidecar manifest digest does not recompute.
        cand_bad = dict(cand)
        cand_bad["replay-source-identity.json"] = sidecar_json(CAND_REV, "2" * 40, manifest="c" * 64)
        code, out = self.run_compare(ref, cand_bad, policy=replay_policy(),
                                     extra=expected_args(cand_manifest="c" * 64))
        self.assertEqual(code, 2, out); self.assertIn("self-inconsistent", out)
        # Dirty candidate sidecar rejected for clean qualification.
        cand_dirty = dict(cand)
        cand_dirty["replay-source-identity.json"] = sidecar_json(CAND_REV, "2" * 40, clean=False)
        code, out = self.run_compare(ref, cand_dirty, policy=replay_policy(), extra=expected_args())
        self.assertEqual(code, 2, out); self.assertIn("clean verified", out)
        # Expected manifest supplied but different from the genuine recomputed digest.
        code, out = self.run_compare(ref, cand, policy=replay_policy(),
                                     extra=expected_args(cand_manifest="d" * 64))
        self.assertEqual(code, 2, out); self.assertIn("!= expected", out)

    def test_cmp22_filter_semantics_suffix_union_and_empty_selector(self):
        pol_suffix = {"files": [{"pattern": "**/*.csv", "type": "csv", "volatile_columns": ["value"],
                                 "volatile_row_filter": {"column": "stage", "value_suffix": "_ms"}}]}
        ref = {"t.csv": "stage,value\nroute_ms,1\nother,1\n"}
        cand = {"t.csv": "stage,value\nroute_ms,9\nother,1\n"}
        code, out = self.run_compare(ref, cand, policy=pol_suffix)
        self.assertEqual(code, 0, out)
        pol_union = {"files": [{"pattern": "**/*.csv", "type": "csv", "volatile_columns": ["value"],
                                "volatile_row_filter": {"column": "stage", "values": ["accumulation"],
                                                        "value_suffix": ["_ms"]}}]}
        code, out = self.run_compare({"t.csv": "stage,value\naccumulation,1\nroute_ms,1\nscience,1\n"},
                                     {"t.csv": "stage,value\naccumulation,9\nroute_ms,9\nscience,1\n"},
                                     policy=pol_union)
        self.assertEqual(code, 0, out)
        pol_empty = {"files": [{"pattern": "**/*.csv", "type": "csv", "volatile_columns": ["value"],
                                "volatile_row_filter": {"column": "stage", "value_suffix": ""}}]}
        code, out = self.run_compare(ref, cand, policy=pol_empty)
        self.assertEqual(code, 2, out)
        pol_none = {"files": [{"pattern": "**/*.csv", "type": "csv", "volatile_columns": ["value"],
                               "volatile_row_filter": {"column": "stage"}}]}
        code, out = self.run_compare(ref, cand, policy=pol_none)
        self.assertEqual(code, 2, out)

    def test_cmp23_header_shape_and_typed_volatile_edges(self):
        plain = {"files": [{"pattern": "**/*.csv", "type": "csv"}]}
        dup = {"a.csv": "x,x\n1,2\n"}
        code, out = self.run_compare(dup, dup, policy=plain)
        self.assertNotEqual(code, 0, out); self.assertIn("duplicate", out)
        header_only = {"a.csv": "x,y\n"}
        code, out = self.run_compare(header_only, header_only, policy=plain)
        self.assertEqual(code, 0, out)
        too_long = {"a.csv": "x,y\n1,2,3\n"}
        code, out = self.run_compare(too_long, too_long, policy=plain)
        self.assertNotEqual(code, 0, out)
        nan_ref = {"data.csv": "id,value,elapsed_ms\n1,10,NaN\n"}
        code, out = self.run_compare(nan_ref, nan_ref)
        self.assertNotEqual(code, 0, out); self.assertIn("NaN", out)

    def test_cmp24_row_count_volatile_typed_and_all_volatile_only(self):
        policy = {"files": [{"pattern": "gc.csv", "type": "csv", "row_count_volatile": True,
                             "volatile_columns": ["gc_id", "duration_ms"]}]}
        ref = {"gc.csv": "gc_id,duration_ms\n1,10\n2,20\n"}
        cand = {"gc.csv": "gc_id,duration_ms\n7,70\n"}
        code, out = self.run_compare(ref, cand, policy=policy)
        self.assertEqual(code, 0, out)
        bad = {"gc.csv": "gc_id,duration_ms\n7,FAKE\n"}
        code, out = self.run_compare(ref, bad, policy=policy)
        self.assertNotEqual(code, 0, out); self.assertIn("FAKE", out)
        policy_mixed = {"files": [{"pattern": "gc.csv", "type": "csv", "row_count_volatile": True,
                                   "volatile_columns": ["duration_ms"]}]}
        code, out = self.run_compare(ref, cand, policy=policy_mixed)
        self.assertNotEqual(code, 0, out); self.assertIn("row_count_volatile", out)

    def test_cmp26_declared_legacy_row_alignment_only_where_declared(self):
        header = "a,b,c,d\n"
        legacy_ref = {"regional-routing-context.csv": header + "1,2,3\n"}  # omits empty c
        fixed_cand = {"regional-routing-context.csv": header + "1,2,,3\n"}
        policy = {"files": [{"pattern": "**/regional-routing-context.csv", "type": "csv",
                             "legacy_insert_empty_before_column": "c"},
                            {"pattern": "**/*.csv", "type": "csv"}]}
        code, out = self.run_compare(legacy_ref, fixed_cand, policy=policy)
        self.assertEqual(code, 0, out)
        # Same ragged pair under a generic rule (no declared adaptation) is rejected.
        generic = {"files": [{"pattern": "**/*.csv", "type": "csv"}]}
        code, out = self.run_compare({"x.csv": header + "1,2,3\n"}, {"x.csv": header + "1,2,3\n"}, policy=generic)
        self.assertNotEqual(code, 0, out)
        # A different missing field is not silently aligned into equality.
        shifted_cand = {"regional-routing-context.csv": header + "1,,2,3\n"}
        code, out = self.run_compare(legacy_ref, shifted_cand, policy=policy)
        self.assertNotEqual(code, 0, out)

    def test_cmp25_no_stale_receipt_after_admission_failure(self):
        with tempfile.TemporaryDirectory() as td:
            td = Path(td)
            for side in ("ref", "cand"):
                (td / side).mkdir()
                (td / side / "qualification-checkpoints.csv").write_text(
                    CHECKPOINT_H + f"1,FORGED,{LEGACY_FP},inputfp\n")
            out_path = td / "receipt.json"
            out_path.write_text('{"stale": true}\n')
            proc = subprocess.run([sys.executable, str(COMPARATOR), "--reference", str(td / "ref"),
                                   "--candidate", str(td / "cand"), "--policy",
                                   str(ROOT / "tools/research/policies/terrain-hierarchy-phase3a2b-replay.json"),
                                   "--out", str(out_path), *expected_args()],
                                  capture_output=True, text=True)
            self.assertEqual(proc.returncode, 2, proc.stdout + proc.stderr)
            self.assertFalse(out_path.exists())


if __name__ == "__main__":
    unittest.main()
