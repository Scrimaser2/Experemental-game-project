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


class AuditHardeningTest(unittest.TestCase):
    """AUD-51-01..04 regressions."""

    def test_logical_scc_same_exact_package_distinct_layers(self):
        # Two classes in ONE exact package mapped to distinct logical layers
        # with reciprocal references: exact SCC = 0, logical SCC = 1.
        inventory = {"fixa.A": "fixa", "fixa.B": "fixa"}
        policy = {
            "packages": {"fixa": "fixa"},
            "class_overrides": {"fixa.A": "layer1", "fixa.B": "layer2"},
            "required_packages": ["fixa"],
        }
        report, violations = pg.analyze(
            inventory, [("fixa.A", "fixa.B"), ("fixa.B", "fixa.A")], policy)
        self.assertEqual([], report["sccs"])
        self.assertEqual(1, len(report["logical_sccs"]))
        self.assertEqual(["layer1", "layer2"], report["logical_sccs"][0]["nodes"])
        reps = report["logical_sccs"][0]["representative_edges"]
        self.assertEqual(2, len(reps))
        self.assertTrue(any(v["kind"] == "logical-cycle" for v in violations))

    def test_logical_three_layer_cycle_and_acyclic_counterpart(self):
        inventory = {"fixa.A": "fixa", "fixa.B": "fixa", "fixa.C": "fixa"}
        policy = {
            "packages": {"fixa": "fixa"},
            "class_overrides": {"fixa.A": "l1", "fixa.B": "l2", "fixa.C": "l3"},
            "required_packages": ["fixa"],
        }
        report, violations = pg.analyze(
            inventory, [("fixa.A", "fixa.B"), ("fixa.B", "fixa.C"), ("fixa.C", "fixa.A")], policy)
        self.assertEqual(1, len(report["logical_sccs"]))
        self.assertEqual(["l1", "l2", "l3", "l1"], report["logical_sccs"][0]["cycle_path"])
        _, violations2 = pg.analyze(
            inventory, [("fixa.A", "fixa.B"), ("fixa.B", "fixa.C")], policy)
        self.assertEqual([], violations2)

    def test_mixed_override_does_not_classify_siblings(self):
        # One overridden class in an otherwise unknown package: the sibling
        # must still be rejected per-class (AUD-51-04).
        inventory = {"newpkg.Known": "newpkg", "newpkg.Unknown": "newpkg"}
        policy = {
            "packages": {"a": "a"},
            "class_overrides": {"newpkg.Known": "special"},
            "required_packages": ["a"],
        }
        _, violations = pg.analyze(inventory, [], policy)
        unclassified = [v for v in violations if v["kind"] == "unclassified-class"]
        self.assertEqual(["newpkg.Unknown"], [v["source"] for v in unclassified])

    def test_coverage_manifest_missing_and_ghost_rejected_isolated_accepted(self):
        inventory = {"a.A": "a", "a.Isolated": "a"}
        policy = {"packages": {"a": "a"}, "required_packages": ["a"]}
        _, violations = pg.analyze(inventory, [], policy, analyzed={"a.A"})
        self.assertTrue(any(v["kind"] == "unanalyzed-class" and v["source"] == "a.Isolated"
                            for v in violations))
        _, violations2 = pg.analyze(inventory, [], policy, analyzed={"a.A", "a.Isolated", "a.Ghost"})
        self.assertTrue(any(v["kind"] == "analyzed-not-in-inventory" for v in violations2))
        _, violations3 = pg.analyze(inventory, [], policy, analyzed={"a.A", "a.Isolated"})
        self.assertEqual([], violations3)

    def test_source_not_in_inventory_fails_closed(self):
        inventory = {"a.A": "a"}
        policy = {"packages": {"a": "a"}, "required_packages": ["a"]}
        _, violations = pg.analyze(inventory, [("a.Ghost", "a.A")], policy)
        self.assertTrue(any(v["kind"] == "source-not-in-inventory" for v in violations))

    def test_unresolved_external_preserved_and_classified(self):
        inventory = {"a.A": "a"}
        policy = {"packages": {"a": "a"}, "required_packages": ["a"]}
        report, violations = pg.analyze(inventory, [
            ("a.A", "kotlin.Metadata", "not found"),
            ("a.A", "org.example.Missing", "not found"),
        ], policy)
        kinds = {(v["kind"], v["target"]) for v in violations}
        self.assertIn(("unresolved-external", "org.example.Missing"), kinds)
        self.assertFalse(any(v["target"] == "kotlin.Metadata" for v in violations))
        expected = [u for u in report["unresolved_references"] if u["kind"] == "unresolved-expected-external"]
        self.assertEqual(["kotlin.Metadata"], [u["target"] for u in expected])

    def test_parse_jdeps_archive_headers_and_not_found(self):
        text = (
            "A.class -> not found\n"
            "   a.A -> b.B  B.class\n"
            "   a.A -> kotlin.Metadata  not found\n"
            "   a.A -> org.example.Missing  not found\n"
        )
        edges, headers = pg.parse_jdeps(text)
        self.assertEqual([("A.class", "not found", "")], headers)
        self.assertIn(("a.A", "b.B", "B.class"), edges)
        self.assertIn(("a.A", "kotlin.Metadata", "not found"), edges)
        self.assertIn(("a.A", "org.example.Missing", "not found"), edges)

    def test_invalid_policy_unknown_logical_node(self):
        inventory = {"a.A": "a"}
        policy = {"packages": {"a": "a"}, "required_packages": ["a"],
                  "forbidden_logical_edges": [{"from": "a", "to": "nowhere", "reason": "x"}]}
        _, violations = pg.analyze(inventory, [], policy)
        self.assertTrue(any(v["kind"] == "invalid-policy" for v in violations))

    def test_coverage_module_scopes_analyzed_requirement(self):
        inventory = {"app.A": "app", "core.C": "core"}
        provenance = {"app.A": {"module": "app"}, "core.C": {"module": "core"}}
        policy = {"packages": {"app": "app", "core": "core"},
                  "required_packages": ["app", "core"], "coverage_module": "app"}
        _, violations = pg.analyze(inventory, [("app.A", "core.C")], policy,
                                    analyzed={"app.A"}, provenance=provenance)
        self.assertEqual([], violations)

    def test_inventory_duplicates_and_malformed_records(self):
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "inv.txt"
            path.write_text(
                "a.A a core main abc123\n"
                "a.A a core test def456\n"
                "mal formed line\n"
                "a.B a\n", encoding="utf-8")
            inventory, provenance, errors = pg.load_inventory(path)
        self.assertEqual({"a.A": "a", "a.B": "a"}, inventory)
        self.assertEqual("core", provenance["a.A"]["module"])
        kinds = {e["kind"] for e in errors}
        self.assertIn("duplicate-inventory", kinds)
        self.assertIn("malformed-inventory", kinds)


if __name__ == "__main__":
    unittest.main()
