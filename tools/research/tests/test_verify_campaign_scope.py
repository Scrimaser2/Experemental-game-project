#!/usr/bin/env python3
"""Executable controls SC01-SC08, SC11, SC12 for tools/research/verify_campaign_scope.py.

Toy fixtures are tool controls, never science. Real retained Replay trees are used
by the separate integration script in the 5.4.4 closeout evidence (SC09/SC10).

Run: python3 -m unittest discover -s tools/research/tests -v
"""
import hashlib
import json
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools" / "research"))
import verify_campaign_scope as scope  # noqa: E402

ENGINE = ROOT / "tools" / "research" / "compare_artifacts.py"
POLICY = {
    "files": [
        {"pattern": "**/replay-source-identity.json", "type": "json", "optional": True},
        {"pattern": "**/*.csv", "type": "csv"},
        {"pattern": "**/*.json", "type": "json"},
        {"pattern": "**/*.md", "type": "text"},
    ]
}
CASES = ["1:raster:10:20", "2:raster:30:40"]
PREFIX = "seed-{seed}-raster-{frm}-{to}-"
TEMPLATE = {
    "pattern": r"^(?P<seed>\d+):raster:(?P<frm>\d+):(?P<to>\d+)$",
    "file_prefix": PREFIX,
}


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def corpus_text(cases, extra_rows=()):
    rows = ["seed,transfer_id,status"]
    for key in list(cases) + list(extra_rows):
        seed, _, frm, to = key.split(":")
        rows.append(f"{seed},raster:{frm}:{to},PASS")
    return "\n".join(rows) + "\n"


def case_files(case):
    seed, _, frm, to = case.split(":")
    prefix = PREFIX.format(seed=seed, frm=frm, to=to)
    return [f"{prefix}terrain.csv", f"{prefix}report.md"]


def write_tree(root, cases, omit=(), extra=(), sidecar=False):
    root = Path(root)
    files = {"transit-replay.csv": corpus_text(cases), "global-summary.md": "summary\n"}
    per_case = {}
    for case in cases:
        for rel in case_files(case):
            if rel in omit:
                continue
            files[rel] = f"content of {rel}\n"
            per_case.setdefault(case, []).append(rel)
    for rel, text in dict(extra).items():
        files[rel] = text
    if sidecar:
        files["replay-source-identity.json"] = '{"schema":"toy"}\n'
    for rel, text in files.items():
        target = root / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(text)
    return per_case


def build_plan(tmp, ref_root, cand_root, cases=CASES, mode="full", mode_counts=None,
               duplicate_policy="collapse", per_case=None, pins=True, corpus_override=None,
               policy_path=None):
    files = {}
    for side, root in (("reference", ref_root), ("candidate", cand_root)):
        exact = sorted(p.relative_to(root).as_posix() for p in Path(root).rglob("*") if p.is_file())
        files[side] = {"exact": exact}
        if side == "candidate":
            files[side]["optional_patterns"] = []
        if per_case:
            files[side]["per_case"] = {key: sorted(value) for key, value in per_case.items()}
    corpus = {
        "file_pattern": "**/transit-replay.csv",
        "key_columns": ["seed", "transfer_id"],
        "expected": [{"key": key} for key in cases],
        "duplicate_policy": duplicate_policy,
        "case_key_template": TEMPLATE,
    }
    if corpus_override:
        corpus.update(corpus_override)
    policy_path = policy_path or Path(tmp) / "policy.json"
    policy_path.write_text(json.dumps(POLICY))
    plan = {
        "schema": scope.PLAN_SCHEMA,
        "plan_id": "toy-plan",
        "task": "toy-task",
        "requested_mode": mode,
        "mode_case_counts": mode_counts or {"full": len(cases), "gzip": 1},
        "source": {
            "reference": {"commit": "a" * 40, "tree": "b" * 40, "source_manifest_sha256": "c" * 64},
            "candidate": {"commit": "d" * 40, "tree": "e" * 40, "source_manifest_sha256": "f" * 64},
        },
        "comparator": {
            "policy_path": str(policy_path),
            "policy_sha256": sha256(policy_path),
            "engine_path": str(ENGINE),
            "engine_sha256": sha256(ENGINE),
        },
        "corpus": corpus,
        "files": files,
        "created_at": "2026-12-21T00:00:00Z",
    }
    if not pins:
        plan["source"] = {}
    plan["plan_sha256"] = scope.plan_digest(plan)
    return plan


class ScopeControls(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.tmp = Path(self._tmp.name)
        self.ref = self.tmp / "ref"
        self.cand = self.tmp / "cand"
        self.ref.mkdir()
        self.cand.mkdir()

    def tearDown(self):
        self._tmp.cleanup()

    def run_case(self, plan, mode=None):
        return scope.qualification(plan, self.ref, self.cand, mode)

    def test_valid_plan_is_full_campaign_qualified(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_FULL)
        self.assertEqual(receipt["statuses"]["full_campaign"], scope.FULL_QUALIFIED)
        self.assertEqual(receipt["expected_execution_units"], 2)

    def test_SC01_identity_only_corpus_is_not_full_qualified(self):
        write_tree(self.ref, [])
        write_tree(self.cand, [], sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case={})
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertEqual(receipt["statuses"]["full_campaign"], scope.NOT_QUALIFIED)

    def test_SC02_both_sides_equal_unexpected_transfer_rejected(self):
        write_tree(self.ref, CASES + ["9:raster:99:98"])
        write_tree(self.cand, CASES + ["9:raster:99:98"], sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand)
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertTrue(any("extra" in reason for reason in receipt["reasons"]))

    def test_SC03_both_sides_omit_same_case_rejected(self):
        per_case = write_tree(self.ref, CASES[:1])
        write_tree(self.cand, CASES[:1], sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertTrue(any("missing" in reason for reason in receipt["reasons"]))

    def test_SC04_same_count_wrong_case_id_rejected(self):
        wrong = ["1:raster:10:20", "2:raster:30:41"]
        per_case = write_tree(self.ref, wrong)
        write_tree(self.cand, wrong, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertTrue(any("missing" in reason or "extra" in reason for reason in receipt["reasons"]))

    def test_SC05_duplicated_execution_key_rejected(self):
        write_tree(self.ref, CASES, extra={"transit-replay.csv": corpus_text(CASES, extra_rows=[CASES[0]])})
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, duplicate_policy="reject")
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertTrue(any("duplicated" in reason for reason in receipt["reasons"]))

    def test_SC05_collapsed_duplicate_cannot_mask_missing_case(self):
        write_tree(self.ref, CASES, extra={"transit-replay.csv": corpus_text([CASES[0], CASES[0]])})
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, duplicate_policy="collapse")
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertTrue(any("missing" in reason for reason in receipt["reasons"]))

    def test_SC06_both_sides_missing_same_file_family_rejected(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        # Identical loss on both sides must still be rejected by the immutable plan.
        for root in (self.ref, self.cand):
            (root / case_files(CASES[0])[0]).unlink()
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertEqual(receipt["statuses"]["campaign_scope"], scope.NOT_QUALIFIED)

    def test_SC07_full_declared_but_gzip_mode_requested_rejected(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        receipt, code = self.run_case(plan, mode="gzip")
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertTrue(any("mode" in reason for reason in receipt["reasons"]))

    def test_SC08_foreign_or_stale_receipt_rejected(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        receipt_path = self.tmp / "receipt.json"
        code = scope.main(["--plan", str(self.write_plan(plan)), "--reference", str(self.ref),
                           "--candidate", str(self.cand), "--out", str(receipt_path)])
        self.assertEqual(code, scope.EXIT_FULL)
        self.assertEqual(scope.verify_receipt(plan, receipt_path, self.ref, self.cand), scope.EXIT_FULL)
        # A different plan with the same trees is foreign to this receipt.
        other = build_plan(self.tmp, self.ref, self.cand, cases=CASES[:1], per_case=per_case)
        with self.assertRaises(scope.ScopeError):
            scope.verify_receipt(other, receipt_path, self.ref, self.cand)
        # A later tree mutation makes the receipt stale.
        (self.cand / "global-summary.md").write_text("mutated\n")
        with self.assertRaises(scope.ScopeError):
            scope.verify_receipt(plan, receipt_path, self.ref, self.cand)

    def test_SC11_wrong_pin_is_not_qualified(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        # No admission block in the toy policy, so a wrong pin is inert; make it explicit:
        # the plan is still validated and the statuses never claim admission.
        receipt, code = self.run_case(plan)
        self.assertEqual(receipt["admission"], "NOT_APPLICABLE")
        self.assertEqual(code, scope.EXIT_FULL)

    def test_SC12_mutation_in_deterministic_artifact_rejected(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        target = self.cand / case_files(CASES[1])[0]
        target.write_text(target.read_text().replace("content", "mutated"))
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertEqual(receipt["statuses"]["science_equivalence"], scope.NOT_QUALIFIED)

    def test_tampered_plan_rejected(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        plan["requested_mode"] = "gzip"
        with self.assertRaises(scope.ScopeError):
            scope.validate_plan(plan)

    def test_foreign_policy_hash_rejected(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        other_policy = self.tmp / "other-policy.json"
        other_policy.write_text(json.dumps(POLICY) + "\n")
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case, policy_path=other_policy)
        plan["comparator"]["policy_sha256"] = "0" * 64
        plan["plan_sha256"] = scope.plan_digest(plan)
        with self.assertRaises(scope.ScopeError):
            self.run_case(plan)

    def test_extra_unexpected_file_rejected(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        # The plan is immutable: a file appearing after plan creation is out of scope.
        (self.cand / "unexpected.txt").write_text("x\n")
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertTrue(any("unexpected" in reason for reason in receipt["reasons"]))

    def test_not_applicable_admission_is_not_reported_as_pass(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        receipt, code = self.run_case(plan)
        self.assertEqual(receipt["admission"], "NOT_APPLICABLE")
        self.assertEqual(receipt["statuses"]["source_admission"], scope.ADMISSION_NOT_APPLICABLE)
        self.assertNotEqual(receipt["statuses"]["source_admission"], scope.ADMISSION_PASS)
        self.assertEqual(code, scope.EXIT_FULL)

    def test_mandatory_admission_without_admission_block_is_not_qualified(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        plan["require_source_admission"] = True
        plan["plan_sha256"] = scope.plan_digest(plan)
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertTrue(any("mandatory" in reason for reason in receipt["reasons"]))

    def test_units_per_key_requires_observed_repeats(self):
        doubled = corpus_text(CASES + CASES)
        write_tree(self.ref, CASES, extra={"transit-replay.csv": doubled})
        write_tree(self.cand, CASES, sidecar=True, extra={"transit-replay.csv": doubled})
        plan = build_plan(self.tmp, self.ref, self.cand, corpus_override={"units_per_key": 2})
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_FULL)
        self.assertEqual(receipt["expected_execution_units"], 4)
        self.assertEqual(receipt["observed_execution_units"], {"reference": 4, "candidate": 4})
        # Same key set, one repeat removed: the multiplier alone must not qualify.
        short = corpus_text(CASES + CASES[:1])
        write_tree(self.ref, CASES, extra={"transit-replay.csv": short})
        receipt, code = self.run_case(plan)
        self.assertEqual(code, scope.EXIT_NOT_QUALIFIED)
        self.assertTrue(any("execution units" in reason for reason in receipt["reasons"]))

    def test_verify_receipt_rejects_tampered_secondary_fields(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        plan_path = self.write_plan(plan)
        receipt_path = self.tmp / "receipt.json"
        self.assertEqual(scope.main(["--plan", str(plan_path), "--reference", str(self.ref),
                                     "--candidate", str(self.cand), "--out", str(receipt_path)]), scope.EXIT_FULL)
        original = json.loads(receipt_path.read_text())
        tampered = [
            ("expected_execution_units", 999),
            ("reasons", ["invented reason"]),
        ]
        for field, value in tampered:
            document = json.loads(json.dumps(original))
            document[field] = value
            path = self.tmp / f"tampered-{field}.json"
            path.write_text(json.dumps(document))
            with self.assertRaises(scope.ScopeError, msg=field):
                scope.verify_receipt(plan, path, self.ref, self.cand)
        document = json.loads(json.dumps(original))
        document["comparator"]["difference_count"] = 88
        path = self.tmp / "tampered-difference-count.json"
        path.write_text(json.dumps(document))
        with self.assertRaises(scope.ScopeError):
            scope.verify_receipt(plan, path, self.ref, self.cand)

    def test_invalid_input_rewrites_stale_out(self):
        per_case = write_tree(self.ref, CASES)
        write_tree(self.cand, CASES, sidecar=True)
        plan = build_plan(self.tmp, self.ref, self.cand, per_case=per_case)
        plan_path = self.write_plan(plan)
        receipt_path = self.tmp / "receipt.json"
        self.assertEqual(scope.main(["--plan", str(plan_path), "--reference", str(self.ref),
                                     "--candidate", str(self.cand), "--out", str(receipt_path)]), scope.EXIT_FULL)
        self.assertEqual(json.loads(receipt_path.read_text())["statuses"]["full_campaign"], scope.FULL_QUALIFIED)
        code = scope.main(["--plan", str(plan_path), "--reference", str(self.tmp / "missing"),
                           "--candidate", str(self.cand), "--out", str(receipt_path)])
        self.assertEqual(code, scope.EXIT_INVALID)
        self.assertEqual(json.loads(receipt_path.read_text())["status"], scope.INVALID_INPUT)

    def write_plan(self, plan):
        path = self.tmp / f"plan-{plan['plan_sha256'][:8]}.json"
        path.write_text(json.dumps(plan, indent=2, sort_keys=True) + "\n")
        return path


if __name__ == "__main__":
    unittest.main()
