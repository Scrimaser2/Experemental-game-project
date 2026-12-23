#!/usr/bin/env python3
"""Executable controls for tools/rendering/verify_gl_qualification.py.

The valid pair is the real Phase 3B.4a.5.5 GL qualification report pair (provenance in
data/README.md). Every other test starts from a fresh deep copy and mutates exactly one
fact. PNG controls generate their own images, so no external capture is needed.

Run: python3 -m unittest discover -s tools/rendering/tests -v
"""
import contextlib
import copy
import io
import json
import shutil
import struct
import sys
import tempfile
import unittest
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools" / "rendering"))
import verify_gl_qualification as gl  # noqa: E402

PLAN = ROOT / "tools" / "rendering" / "gl-qualification-plan.json"
DATA = Path(__file__).resolve().parent / "data"
REFERENCE = DATA / "reference-report.json"
CANDIDATE = DATA / "candidate-report.json"


def load(path):
    return json.loads(Path(path).read_text())


def run_cli(*arguments):
    """Runs the CLI in-process and returns (exit code, parsed stdout)."""
    buffer = io.StringIO()
    with contextlib.redirect_stdout(buffer):
        code = gl.main([str(argument) for argument in arguments])
    return code, json.loads(buffer.getvalue())


def png(width, height, rgba):
    """Minimal 8-bit RGBA PNG writer for test fixtures."""
    stride = width * 4
    raw = b"".join(b"\x00" + bytes(rgba[y * stride:(y + 1) * stride]) for y in range(height))

    def chunk(kind, payload):
        return (struct.pack(">I", len(payload)) + kind + payload
                + struct.pack(">I", zlib.crc32(kind + payload) & 0xFFFFFFFF))

    return (gl.PNG_SIGNATURE
            + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw))
            + chunk(b"IEND", b""))


class GlQualificationTest(unittest.TestCase):
    def setUp(self):
        self.directory = Path(tempfile.mkdtemp(prefix="gl-qualification-"))
        self.addCleanup(shutil.rmtree, self.directory)
        self.plan = gl.load_plan(PLAN)

    def write_pair(self, reference, candidate, suffix=None):
        suffix = suffix or f"pair-{len(list(self.directory.iterdir()))}"
        directory = self.directory / suffix
        directory.mkdir()
        paths = []
        for name, document in (("reference", reference), ("candidate", candidate)):
            path = directory / f"{name}-report.json"
            path.write_text(json.dumps(document, indent=2) + "\n")
            paths.append(path)
        return paths

    def evaluate_mutation(self, mutate, mode="report"):
        reference = load(REFERENCE)
        candidate = load(CANDIDATE)
        mutate(reference, candidate)
        reference_path, candidate_path = self.write_pair(reference, candidate)
        return gl.evaluate(reference_path, candidate_path, self.plan, mode)

    def assert_invalid(self, mutate, fragment):
        with self.assertRaises(gl.InvalidInput) as caught:
            self.evaluate_mutation(mutate)
        self.assertIn(fragment, str(caught.exception))

    # -- valid pair and report-data comparison ------------------------------

    def test_real_pair_is_valid_and_equal(self):
        result = gl.evaluate(REFERENCE, CANDIDATE, self.plan)
        self.assertEqual("PASS", result["status"])
        self.assertEqual(0, result["exitCode"])
        self.assertEqual("PASS", result["results"][gl.REPORT_VALID])
        self.assertEqual("PASS", result["results"][gl.LIFECYCLE_VERIFIED])
        self.assertEqual("NOT_RUN", result["results"][gl.PIXELS_EQUIVALENT])
        self.assertEqual(9, len(result["comparison"]["compared"]))
        self.assertEqual(["09-world-time-seed"], result["comparison"]["excluded"])

    def test_consistent_hash_change_is_a_difference_not_invalid(self):
        def mutate(reference, candidate):
            changed = "1" * 64
            capture = candidate["captures"][0]
            capture["pngSha256"] = changed
            for event in candidate["events"]:
                if event["event"] == "capture" and "id=01-menu-initial" in event["detail"]:
                    event["detail"] = event["detail"].replace(
                        "pngSha256=" + load(REFERENCE)["captures"][0]["pngSha256"], "pngSha256=" + changed)
        result = self.evaluate_mutation(mutate)
        self.assertEqual("DIFFERENT", result["status"])
        self.assertEqual(1, result["exitCode"])

    def test_capture_event_mismatch_is_invalid(self):
        def mutate(reference, candidate):
            candidate["captures"][0]["pngSha256"] = "0" * 64
        self.assert_invalid(mutate, "events.capture[0]")

    # -- G01-G07 reproduction on the new validator -------------------------

    def test_g01_empty_captures_on_both_sides_is_invalid(self):
        self.assert_invalid(lambda r, c: (r.__setitem__("captures", []), c.__setitem__("captures", [])), "captures")

    def test_g02_missing_first_frame_on_both_sides_is_invalid(self):
        self.assert_invalid(
            lambda r, c: (r.__setitem__("captures", r["captures"][1:]), c.__setitem__("captures", c["captures"][1:])),
            "captures")

    def test_g03_first_frame_declared_nondeterministic_is_invalid(self):
        def mutate(reference, candidate):
            reference["captures"][0]["deterministic"] = False
            candidate["captures"][0]["deterministic"] = False
        self.assert_invalid(mutate, "deterministic")

    def test_g04_reversed_candidate_order_is_invalid(self):
        self.assert_invalid(lambda r, c: c.__setitem__("captures", list(reversed(c["captures"]))), "out of order")

    def test_g05_duplicate_id_is_invalid(self):
        self.assert_invalid(lambda r, c: c["captures"].append(copy.deepcopy(c["captures"][0])), "captures")

    def test_g07_gl_errors_forbid_qualification(self):
        self.assert_invalid(lambda r, c: c.__setitem__("glErrors", ["frame=5 error=0x500"]), "GL errors")

    # -- strict schema ------------------------------------------------------

    def test_failed_flag_must_be_a_real_boolean(self):
        self.assert_invalid(lambda r, c: c.__setitem__("failed", True), "failed")
        self.assert_invalid(lambda r, c: c.__setitem__("failed", "false"), "JSON boolean")

    def test_null_and_unknown_and_extra_fields_are_rejected(self):
        self.assert_invalid(lambda r, c: c.__setitem__("glErrors", None), "glErrors")
        self.assert_invalid(lambda r, c: c["gl"].__setitem__("extra", "x"), "keys")
        self.assert_invalid(lambda r, c: c["captures"][0].__setitem__("width", None), "width")

    def test_duplicate_json_key_is_rejected(self):
        text = REFERENCE.read_text().replace('"failed": false', '"failed": false, "failed": false', 1)
        path = self.directory / "duplicate.json"
        path.write_text(text)
        with self.assertRaises(gl.InvalidInput) as caught:
            gl.load_json(path)
        self.assertIn("duplicate JSON key", str(caught.exception))

    def test_unknown_capture_id_is_invalid(self):
        def mutate(reference, candidate):
            candidate["captures"][9]["id"] = "11-unknown"
        self.assert_invalid(mutate, "unknown id")

    def test_extra_capture_on_either_side_is_invalid(self):
        def extra(reference, candidate):
            candidate["captures"].append(copy.deepcopy(candidate["captures"][-1]))
            candidate["captures"][-1]["id"] = "11-extra"
        self.assert_invalid(extra, "captures")
        def extra_reference(reference, candidate):
            reference["captures"].append(copy.deepcopy(reference["captures"][-1]))
            reference["captures"][-1]["id"] = "11-extra"
        self.assert_invalid(extra_reference, "captures")

    # -- storyline and lifecycle -------------------------------------------

    def test_skipped_09_is_invalid(self):
        def mutate(reference, candidate):
            for report in (reference, candidate):
                report["captures"] = [capture for capture in report["captures"] if capture["id"] != "09-world-time-seed"]
                report["events"] = [event for event in report["events"] if "id=09-world-time-seed" not in event["detail"]]
        self.assert_invalid(mutate, "captures")

    def test_missing_dispose_is_invalid(self):
        def mutate(reference, candidate):
            candidate["events"] = [event for event in candidate["events"] if event["event"] != "dispose"]
        self.assert_invalid(mutate, "dispose")

    def test_dispose_with_live_handle_is_invalid(self):
        def mutate(reference, candidate):
            for event in candidate["events"]:
                if event["event"] == "dispose":
                    event["detail"] = event["detail"].replace("world=0", "world=7")
        self.assert_invalid(mutate, "world handle")

    def test_renderer_change_between_sides_is_invalid(self):
        self.assert_invalid(lambda r, c: c["gl"].__setitem__("renderer", "Other GPU"), "same environment")

    def test_wrong_seed_submission_is_invalid(self):
        def mutate(reference, candidate):
            candidate["events"] = [
                event for event in candidate["events"]
                if not (event["event"] == "keyDown" and event["frame"] == 13 and "key=66" in event["detail"])
            ]
        self.assert_invalid(mutate, "first world")

    def test_cap_and_backspace_run_are_required(self):
        def mutate(reference, candidate):
            removed = 0
            events = []
            for event in candidate["events"]:
                if removed < 5 and event["event"] == "keyDown" and event["frame"] == 10 and "key=67" in event["detail"]:
                    removed += 1
                    continue
                events.append(event)
            candidate["events"] = events
        self.assert_invalid(mutate, "backspaces")

    # -- receipt, stale output, rerun after error ---------------------------

    def test_receipt_is_bound_and_verified(self):
        receipt = self.directory / "receipt.json"
        code, result = run_cli(REFERENCE, CANDIDATE, "--plan", PLAN, "--receipt", receipt,
                               "--reference-revision", "a6c99d6", "--candidate-revision", "candidate")
        self.assertEqual(0, code)
        document = load(receipt)
        self.assertEqual("PASS", document["status"])
        self.assertEqual(gl.sha256_file(PLAN), document["plan"]["sha256"])
        self.assertEqual(gl.sha256_file(REFERENCE), document["inputs"]["reference"]["sha256"])
        code, _ = run_cli(REFERENCE, CANDIDATE, "--plan", PLAN, "--verify-receipt", receipt,
                          "--reference-revision", "a6c99d6", "--candidate-revision", "candidate")
        self.assertEqual(0, code)

    def test_stale_receipt_is_rejected(self):
        receipt = self.directory / "receipt.json"
        run_cli(REFERENCE, CANDIDATE, "--plan", PLAN, "--receipt", receipt)
        reference = load(REFERENCE)
        reference["gl"]["renderer"] = "Another GPU"
        path, _ = self.write_pair(reference, load(CANDIDATE), "changed")
        code, _ = run_cli(path, CANDIDATE, "--plan", PLAN, "--verify-receipt", receipt)
        self.assertEqual(2, code)

    def test_error_after_pass_rewrites_the_receipt(self):
        receipt = self.directory / "receipt.json"
        run_cli(REFERENCE, CANDIDATE, "--plan", PLAN, "--receipt", receipt)
        self.assertEqual("PASS", load(receipt)["status"])
        broken = load(CANDIDATE)
        broken["failed"] = True
        _, path = self.write_pair(load(REFERENCE), broken, "broken")
        code, _ = run_cli(REFERENCE, path, "--plan", PLAN, "--receipt", receipt)
        self.assertEqual(2, code)
        self.assertEqual("INVALID", load(receipt)["status"])

    # -- full mode: PNG bytes, decoded pixels, first difference ------------

    _full_template = None

    def _full_pair(self):
        if GlQualificationTest._full_template is None:
            reference = load(REFERENCE)
            candidate = load(CANDIDATE)
            images = {}
            for report in (reference, candidate):
                for capture in report["captures"]:
                    width, height = capture["width"], capture["height"]
                    rgba = bytes([16, 32, 48, 255]) * (width * height)
                    data = png(width, height, rgba)
                    images[capture["id"]] = data
                    digest = gl.hashlib.sha256(data).hexdigest()
                    capture["pngSha256"] = digest
                    for event in report["events"]:
                        if event["event"] == "capture" and f"id={capture['id']}" in event["detail"]:
                            fields = gl.detail_fields(event["detail"])
                            event["detail"] = event["detail"].replace(fields["pngSha256"], digest)
            GlQualificationTest._full_template = (reference, candidate, images)
        reference, candidate, images = copy.deepcopy(GlQualificationTest._full_template)
        reference_dir = self.directory / "reference-png"
        candidate_dir = self.directory / "candidate-png"
        reference_dir.mkdir()
        candidate_dir.mkdir()
        for capture_id, data in images.items():
            (reference_dir / f"{capture_id}.png").write_bytes(data)
            (candidate_dir / f"{capture_id}.png").write_bytes(data)
        reference_path, candidate_path = self.write_pair(reference, candidate, "full")
        return reference_path, candidate_path, reference_dir, candidate_dir, candidate

    def test_full_mode_verifies_images_and_pixels(self):
        reference_path, candidate_path, reference_dir, candidate_dir, _ = self._full_pair()
        result = gl.evaluate(reference_path, candidate_path, self.plan, "full", reference_dir, candidate_dir)
        self.assertEqual("PASS", result["status"])
        self.assertEqual("PASS", result["results"][gl.IMAGE_BYTES_VERIFIED])
        self.assertEqual("PASS", result["results"][gl.PIXELS_EQUIVALENT])

    def test_full_mode_reports_first_differing_pixel(self):
        reference_path, candidate_path, reference_dir, candidate_dir, candidate = self._full_pair()
        target = candidate_dir / "04-world-first.png"
        width, height = 1920, 1080
        rgba = bytearray(bytes([16, 32, 48, 255]) * (width * height))
        index = (10 * width + 7) * 4
        rgba[index:index + 4] = bytes([1, 2, 3, 254])
        data = png(width, height, bytes(rgba))
        target.write_bytes(data)
        digest = gl.hashlib.sha256(data).hexdigest()
        capture = next(entry for entry in candidate["captures"] if entry["id"] == "04-world-first")
        capture["pngSha256"] = digest
        for event in candidate["events"]:
            if event["event"] == "capture" and "id=04-world-first" in event["detail"]:
                event["detail"] = event["detail"].replace(
                    gl.detail_fields(event["detail"])["pngSha256"], digest)
        candidate_path = self.directory / "full" / "candidate-report.json"
        candidate_path.write_text(json.dumps(candidate, indent=2) + "\n")
        result = gl.evaluate(reference_path, candidate_path, self.plan, "full", reference_dir, candidate_dir)
        self.assertEqual("DIFFERENT", result["status"])
        self.assertEqual(1, result["exitCode"])
        self.assertEqual("DIFFERENT", result["results"][gl.PIXELS_EQUIVALENT])
        first = result["pixels"]["compared"][3]["firstDifference"]
        self.assertEqual([7, 10], first["pixel"])
        self.assertEqual("010203fe", first["candidateRGBA"])

    def test_full_mode_rejects_a_corrupted_png(self):
        reference_path, candidate_path, reference_dir, candidate_dir, candidate = self._full_pair()
        target = candidate_dir / "05-world-panned.png"
        data = target.read_bytes()[:-20]
        target.write_bytes(data)
        digest = gl.hashlib.sha256(data).hexdigest()
        capture = next(entry for entry in candidate["captures"] if entry["id"] == "05-world-panned")
        capture["pngSha256"] = digest
        for event in candidate["events"]:
            if event["event"] == "capture" and "id=05-world-panned" in event["detail"]:
                event["detail"] = event["detail"].replace(gl.detail_fields(event["detail"])["pngSha256"], digest)
        candidate_path = self.directory / "full" / "candidate-report.json"
        candidate_path.write_text(json.dumps(candidate, indent=2) + "\n")
        with self.assertRaises(gl.InvalidInput) as caught:
            gl.evaluate(reference_path, candidate_path, self.plan, "full", reference_dir, candidate_dir)
        self.assertIn("PNG", str(caught.exception))

    def test_full_mode_rejects_a_missing_png(self):
        reference_path, candidate_path, reference_dir, candidate_dir, _ = self._full_pair()
        (candidate_dir / "07-menu-returned.png").unlink()
        with self.assertRaises(gl.InvalidInput) as caught:
            gl.evaluate(reference_path, candidate_path, self.plan, "full", reference_dir, candidate_dir)
        self.assertIn("missing PNG", str(caught.exception))


if __name__ == "__main__":
    unittest.main()
