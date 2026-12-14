import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import package_graph as pg


def analyze(packages, edges, extra_policy=None):
    """packages: {pkg: [class names]}; edges: [(src_fqcn, dst_fqcn)]"""
    inventory = {}
    for pkg, classes in packages.items():
        for cls in classes:
            inventory[f"{pkg}.{cls}"] = pkg
    policy = {"packages": {pkg: pkg for pkg in packages}, "required_packages": sorted(packages)}
    if extra_policy:
        policy.update(extra_policy)
    report, violations = pg.analyze(inventory, edges, policy)
    return report, violations


class PackageGraphTest(unittest.TestCase):
    def test_acyclic_chain_accepted(self):
        report, violations = analyze(
            {"a": ["A"], "b": ["B"], "c": ["C"]},
            [("a.A", "b.B"), ("b.B", "c.C")])
        self.assertEqual([], violations)
        self.assertEqual([], report["sccs"])

    def test_two_package_cycle_rejected_with_real_path(self):
        report, violations = analyze(
            {"a": ["A"], "b": ["B"]},
            [("a.A", "b.B"), ("b.B", "a.A")])
        self.assertEqual(1, len(report["sccs"]))
        self.assertEqual(["a", "b", "a"], report["sccs"][0]["cycle_path"])
        reps = report["sccs"][0]["representative_edges"]
        self.assertEqual(2, len(reps))
        self.assertTrue(any(v["kind"] == "package-cycle" for v in violations))

    def test_three_package_cycle_complete_path(self):
        report, _ = analyze(
            {"a": ["A"], "b": ["B"], "c": ["C"]},
            [("a.A", "b.B"), ("b.B", "c.C"), ("c.C", "a.A")])
        self.assertEqual(["a", "b", "c", "a"], report["sccs"][0]["cycle_path"])

    def test_diamond_and_disconnected_accepted(self):
        _, violations = analyze(
            {"a": ["A"], "b": ["B"], "c": ["C"], "d": ["D"], "x": ["X"]},
            [("a.A", "b.B"), ("a.A", "c.C"), ("b.B", "d.D"), ("c.C", "d.D")])
        self.assertEqual([], violations)

    def test_cycle_with_tails_only_scc_is_cyclic(self):
        report, _ = analyze(
            {"head": ["H"], "a": ["A"], "b": ["B"], "tail": ["T"]},
            [("head.H", "a.A"), ("a.A", "b.B"), ("b.B", "a.A"), ("b.B", "tail.T")])
        self.assertEqual(1, len(report["sccs"]))
        self.assertEqual(["a", "b"], report["sccs"][0]["packages"])

    def test_same_package_collaboration_accepted(self):
        _, violations = analyze(
            {"a": ["A", "B"]},
            [("a.A", "a.B"), ("a.B", "a.A")])
        self.assertEqual([], violations)

    def test_multiple_sccs_stable_order(self):
        report, _ = analyze(
            {"a": ["A"], "b": ["B"], "c": ["C"], "d": ["D"]},
            [("a.A", "b.B"), ("b.B", "a.A"), ("c.C", "d.D"), ("d.D", "c.C")])
        self.assertEqual([["a", "b"], ["c", "d"]], [s["packages"] for s in report["sccs"]])

    def test_unclassified_package_rejected(self):
        inventory = {"a.A": "a", "newpkg.N": "newpkg"}
        policy = {"packages": {"a": "a"}, "required_packages": ["a"]}
        _, violations = pg.analyze(inventory, [("a.A", "newpkg.N")], policy)
        self.assertTrue(any(v["kind"] == "unclassified-package" for v in violations))

    def test_forbidden_one_way_dependency_without_cycle(self):
        _, violations = analyze(
            {"low": ["L"], "high": ["H"]},
            [("low.L", "high.H")],
            {"forbidden_logical_edges": [
                {"from": "low", "to": "high", "rule": "ARCH-010", "reason": "low must not depend on high"}]})
        self.assertTrue(any(v["kind"] == "forbidden-logical-dependency" for v in violations))

    def test_lower_contract_consumed_by_multiple_higher_accepted(self):
        _, violations = analyze(
            {"contract": ["C"], "upper1": ["U1"], "upper2": ["U2"]},
            [("upper1.U1", "contract.C"), ("upper2.U2", "contract.C")])
        self.assertEqual([], violations)

    def test_empty_scope_fails(self):
        _, violations = pg.analyze({}, [], {"packages": {}, "required_packages": ["a"]})
        self.assertTrue(any(v["kind"] == "empty-scope" for v in violations))
        self.assertTrue(any(v["kind"] == "missing-scope" for v in violations))

    def test_unresolved_internal_class_fails(self):
        inventory = {"a.A": "a"}
        policy = {"packages": {"a": "a"}, "required_packages": ["a"]}
        _, violations = pg.analyze(inventory, [("a.A", "com.dungeonMaster.geography.Missing")], policy)
        self.assertTrue(any(v["kind"] == "unresolved-internal" for v in violations))

    def test_nested_class_edge_crossing_detected(self):
        inventory = {"a.Outer": "a", "a.Outer$Inner": "a", "b.B": "b"}
        policy = {"packages": {"a": "a", "b": "b"}, "required_packages": ["a", "b"]}
        report, violations = pg.analyze(
            inventory, [("a.Outer$Inner", "b.B"), ("b.B", "a.Outer")], policy)
        self.assertEqual(1, len(report["sccs"]))
        reps = report["sccs"][0]["representative_edges"]
        self.assertTrue(any(r["source_class"] == "a.Outer$Inner" for r in reps))

    def test_class_prefix_override_covers_nested_classes(self):
        # Lambda/nested classes generated inside the orchestrator belong to the
        # orchestrator logical node, not to the enclosing stage package.
        inventory = {"stage.S": "stage", "stage.Orchestrator": "stage",
                     "stage.Orchestrator$generate$1": "stage"}
        policy = {
            "packages": {"stage": "stage"},
            "class_prefix_overrides": {"stage.Orchestrator": "orch"},
            "required_packages": ["stage"],
            "forbidden_logical_edges": [
                {"from": "stage", "to": "orch", "rule": "ARCH-010", "reason": "stage must not use orchestrator"}],
        }
        _, violations = pg.analyze(inventory, [("stage.Orchestrator$generate$1", "stage.S")], policy)
        self.assertEqual([], violations)
        _, violations2 = pg.analyze(inventory, [("stage.S", "stage.Orchestrator")], policy)
        self.assertTrue(any(v["kind"] == "forbidden-logical-dependency" for v in violations2))

    def test_class_override_routes_to_logical_node(self):
        inventory = {"stage.S": "stage", "stage.Orchestrator": "stage"}
        policy = {
            "packages": {"stage": "stage"},
            "class_overrides": {"stage.Orchestrator": "orch"},
            "required_packages": ["stage"],
            "forbidden_logical_edges": [
                {"from": "stage", "to": "orch", "rule": "ARCH-010", "reason": "stage must not use orchestrator"}],
        }
        _, violations = pg.analyze(inventory, [("stage.S", "stage.Orchestrator")], policy)
        self.assertTrue(any(v["kind"] == "forbidden-logical-dependency" for v in violations))
        # Orchestrator -> stage is the allowed direction.
        _, violations2 = pg.analyze(inventory, [("stage.Orchestrator", "stage.S")], policy)
        self.assertEqual([], violations2)


if __name__ == "__main__":
    unittest.main()
