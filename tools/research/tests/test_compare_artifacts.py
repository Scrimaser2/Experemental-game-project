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


class ComparatorControls(unittest.TestCase):
    def run_compare(self, ref_files, cand_files, policy=None):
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
             "--candidate", str(tmp / "cand"), "--policy", str(policy_path)],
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


if __name__ == "__main__":
    unittest.main()
