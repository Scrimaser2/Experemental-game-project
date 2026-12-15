#!/usr/bin/env python3
"""Logical package dependency graph analyzer (ARCH-001 / ARCH-010).

Reads `jdeps -verbose:class -filter:none` output plus a checked inventory of the
compiled production classes that were analyzed, builds the exact package graph and
the logical package graph declared by the policy, detects strongly connected
components (Tarjan), emits a real cycle path for every nontrivial SCC, and checks
the declared dependency-direction policy.

Determinism: every collection is sorted before emission; graph algorithms visit
nodes and neighbors in sorted order. The analyzer never invents a cycle: a reported
cycle path is a sequence of package hops each backed by at least one real class
edge, and the representative class edge for every hop is emitted.

Exit status is non-zero when the scope is empty, an internal class cannot be
resolved, an exact package is unclassified, a forbidden SCC exists, or a declared
direction/class policy rule is violated.
"""

import argparse
import csv
import json
import sys
from collections import defaultdict, deque
from pathlib import Path


def package_of(fqcn):
    """Exact JVM package of a binary class name (nested classes keep the package)."""
    if "." not in fqcn:
        return ""
    return fqcn.rsplit(".", 1)[0]


def top_level_of(fqcn):
    return fqcn.split("$", 1)[0]


def parse_jdeps(text):
    """Parse jdeps -verbose:class output.

    Returns (edges, archive_headers) where each edge is a
    (source, target, resolution) triple for an *indented class-level* record.
    `resolution` is the trailing jdeps suffix: a jar/module name, or the
    literal ``not found``. Non-indented lines are archive-level summary
    records (source is a bare ``Foo.class`` file name); they are returned
    separately and never treated as class edges, so an unresolved archive
    summary cannot masquerade as a resolved class dependency.
    """
    edges = []
    archive_headers = []
    for line in text.splitlines():
        if " -> " not in line:
            continue
        indented = line[:1].isspace()
        stripped = line.strip()
        source, rest = stripped.split(" -> ", 1)
        parts = rest.split()
        if len(parts) >= 2 and parts[-2:] == ["not", "found"] and len(parts) > 2:
            # Class-level unresolved record: real target preserved.
            target = parts[0]
            resolution = "not found"
        elif parts[:2] == ["not", "found"]:
            # Archive-level summary: the whole target is the marker.
            target = "not found"
            resolution = ""
        else:
            target = parts[0] if parts else ""
            resolution = parts[1] if len(parts) > 1 else ""
        if not source or not target:
            continue
        if not indented:
            archive_headers.append((source.strip(), target.strip(), resolution.strip()))
            continue
        edges.append((source.strip(), target.strip(), resolution.strip()))
    return edges, archive_headers


def _edge_parts(edge):
    if len(edge) == 3:
        return edge[0], edge[1], edge[2]
    return edge[0], edge[1], ""


def build_graph(inventory, jdeps_edges, internal_prefixes=("com.dungeonMaster.",),
                expected_unresolved_prefixes=("java.", "javax.", "kotlin.", "jdk.", "sun.", "org.jetbrains.")):
    """Build class edges and unresolved-reference findings (AUD-51-02/03).

    Fail-closed semantics:
    - A class-level record whose source is absent from the authoritative
      inventory is reported (``source-not-in-inventory``), never silently
      dropped: the analyzed input and the declared scope must coincide.
    - ``not found`` resolutions are preserved with their real target name.
      Targets under an expected-external prefix (JDK / Kotlin stdlib) are
      recorded as ``unresolved-expected-external``; any other unresolved
      target is a violation. Project-owned prefixes missing from the
      inventory are ``unresolved-internal`` violations regardless of the
      jdeps resolution suffix.
    - Resolved external references (JDK, third-party jars) stay out of the
      internal package graph but are counted by the caller.

    Returns (class_edges, unresolved) where unresolved items carry a
    ``violation`` boolean; expected-external items have it False.
    """
    class_edges = []
    unresolved = []
    seen = set()
    seen_unresolved = set()

    def record(source, target, kind, violation):
        key = (source, target, kind)
        if key in seen_unresolved:
            return
        seen_unresolved.add(key)
        unresolved.append({"source": source, "target": target, "kind": kind, "violation": violation})

    for edge in jdeps_edges:
        source, target, resolution = _edge_parts(edge)
        if source not in inventory:
            record(source, target, "source-not-in-inventory", True)
            continue
        if target in inventory:
            key = (source, target)
            if key in seen:
                continue
            seen.add(key)
            class_edges.append({
                "source": source,
                "target": target,
                "source_package": inventory[source],
                "target_package": inventory[target],
            })
            continue
        if any(target.startswith(p) for p in internal_prefixes):
            record(source, target, "unresolved-internal", True)
        elif resolution == "not found":
            if any(target.startswith(p) for p in expected_unresolved_prefixes):
                record(source, target, "unresolved-expected-external", False)
            else:
                record(source, target, "unresolved-external", True)
        # else: resolved external reference, excluded from the internal graph.
    class_edges.sort(key=lambda e: (e["source"], e["target"]))
    unresolved.sort(key=lambda u: (u["source"], u["target"], u["kind"]))
    return class_edges, unresolved


def package_graph(inventory, class_edges):
    packages = sorted(set(inventory.values()))
    adjacency = {pkg: set() for pkg in packages}
    counts = defaultdict(int)
    for edge in class_edges:
        src_pkg, dst_pkg = edge["source_package"], edge["target_package"]
        if src_pkg == dst_pkg:
            continue
        adjacency[src_pkg].add(dst_pkg)
        counts[(src_pkg, dst_pkg)] += 1
    edges = [{"from": src, "to": dst, "class_references": counts[(src, dst)]}
             for (src, dst) in sorted(counts)]
    return packages, edges, adjacency


def tarjan_scc(nodes, adjacency):
    """Iterative Tarjan SCC in deterministic (sorted) traversal order."""
    index_counter = [0]
    stack = []
    on_stack = set()
    index = {}
    lowlink = {}
    result = []

    for root in sorted(nodes):
        if root in index:
            continue
        work = [(root, iter(sorted(adjacency.get(root, ()))))]
        index[root] = lowlink[root] = index_counter[0]
        index_counter[0] += 1
        stack.append(root)
        on_stack.add(root)
        while work:
            node, neighbours = work[-1]
            advanced = False
            for neighbour in neighbours:
                if neighbour not in index:
                    index[neighbour] = lowlink[neighbour] = index_counter[0]
                    index_counter[0] += 1
                    stack.append(neighbour)
                    on_stack.add(neighbour)
                    work.append((neighbour, iter(sorted(adjacency.get(neighbour, ())))))
                    advanced = True
                    break
                elif neighbour in on_stack:
                    lowlink[node] = min(lowlink[node], index[neighbour])
            if advanced:
                continue
            work.pop()
            if work:
                parent = work[-1][0]
                lowlink[parent] = min(lowlink[parent], lowlink[node])
            if lowlink[node] == index[node]:
                component = []
                while True:
                    member = stack.pop()
                    on_stack.discard(member)
                    component.append(member)
                    if member == node:
                        break
                result.append(sorted(component))
    result.sort()
    return result


def find_cycle_through(start, members, adjacency):
    """Shortest real cycle start -> ... -> start inside the SCC, or None."""
    member_set = set(members)
    best = None
    for first in sorted(adjacency.get(start, ())):
        if first not in member_set:
            continue
        if first == start:
            candidate = [start, start]
        else:
            # BFS from first back to start, restricted to the SCC.
            parent = {first: None}
            queue = deque([first])
            found = False
            while queue and not found:
                node = queue.popleft()
                for nxt in sorted(adjacency.get(node, ())):
                    if nxt not in member_set:
                        continue
                    if nxt == start:
                        parent[nxt] = node
                        found = True
                        break
                    if nxt not in parent:
                        parent[nxt] = node
                        queue.append(nxt)
            if start not in parent:
                continue
            # parent chain walks start -> ... -> first; reverse for first -> ... -> start.
            chain = []
            cursor = start
            while cursor is not None:
                chain.append(cursor)
                cursor = parent[cursor]
            candidate = [start] + list(reversed(chain))
        if best is None or len(candidate) < len(best):
            best = candidate
    return best


def representative_edges(cycle, class_edges):
    reps = []
    class_by_hop = defaultdict(list)
    for edge in class_edges:
        class_by_hop[(edge["source_package"], edge["target_package"])].append(edge)
    for src_pkg, dst_pkg in zip(cycle, cycle[1:]):
        candidates = sorted(class_by_hop.get((src_pkg, dst_pkg), []),
                            key=lambda e: (e["source"], e["target"]))
        if candidates:
            edge = candidates[0]
            reps.append({"from_package": src_pkg, "to_package": dst_pkg,
                         "source_class": edge["source"], "target_class": edge["target"]})
    return reps


def representative_edges_logical(cycle, class_edges, logical_of_class):
    reps = []
    class_by_hop = defaultdict(list)
    for edge in class_edges:
        src_node = logical_of_class.get(edge["source"])
        dst_node = logical_of_class.get(edge["target"])
        if src_node and dst_node:
            class_by_hop[(src_node, dst_node)].append(edge)
    for src_node, dst_node in zip(cycle, cycle[1:]):
        candidates = sorted(class_by_hop.get((src_node, dst_node), []),
                            key=lambda e: (e["source"], e["target"]))
        if candidates:
            edge = candidates[0]
            reps.append({"from_logical": src_node, "to_logical": dst_node,
                         "source_class": edge["source"], "target_class": edge["target"]})
    return reps


def validate_policy(policy):
    """Fail-closed policy validation (AUD-51-04). Returns violation dicts."""
    violations = []
    packages = policy.get("packages", {})
    if not isinstance(packages, dict):
        return [{"rule": "ARCH-010", "kind": "invalid-policy",
                 "message": "policy packages must be an object mapping package -> logical node"}]
    declared_nodes = {v for v in packages.values() if v}
    for pkg, node in packages.items():
        if not pkg or not node:
            violations.append({"rule": "ARCH-010", "kind": "invalid-policy",
                               "message": f"malformed package selector {pkg!r} -> {node!r}"})
    overrides = policy.get("class_overrides", {})
    prefix_overrides = policy.get("class_prefix_overrides", {})
    for fqcn, node in list(overrides.items()) + list(prefix_overrides.items()):
        if not fqcn or not node:
            violations.append({"rule": "ARCH-010", "kind": "invalid-policy",
                               "message": f"malformed class override {fqcn!r} -> {node!r}"})
        declared_nodes.add(node)
    for fqcn, node in overrides.items():
        if fqcn in prefix_overrides and prefix_overrides[fqcn] != node:
            violations.append({"rule": "ARCH-010", "kind": "invalid-policy",
                               "message": f"conflicting overrides for {fqcn}: {node} vs {prefix_overrides[fqcn]}"})
    for rule in policy.get("forbidden_logical_edges", []):
        for endpoint in (rule.get("from"), rule.get("to")):
            if endpoint not in declared_nodes:
                violations.append({"rule": "ARCH-010", "kind": "invalid-policy",
                                   "message": f"forbidden logical edge references undeclared node {endpoint!r}"})
    if not policy.get("required_packages"):
        violations.append({"rule": "ARCH-001", "kind": "invalid-policy",
                           "message": "policy declares no required_packages scope"})
    return violations


def logical_node(fqcn, exact_package, policy):
    overrides = policy.get("class_overrides", {})
    if fqcn in overrides:
        return overrides[fqcn]
    for prefix, node in sorted(policy.get("class_prefix_overrides", {}).items()):
        if fqcn == prefix or fqcn.startswith(prefix + "$") or fqcn.startswith(prefix + "."):
            return node
    return policy.get("packages", {}).get(exact_package)


def analyze(inventory, jdeps_edges, policy, analyzed=None, provenance=None):
    """Full analysis. Returns (report_dict, violations_list).

    `analyzed` (AUD-51-02): optional set of binary class names positively
    proven to have been passed to the analyzer (invocation manifest). When
    supplied, every inventory class must appear in it and vice versa, so a
    class with no outgoing edge is still proven analyzed while stale or
    truncated inventories fail closed. `provenance`: optional fqcn ->
    {module, source_set, path, hash} recorded for each inventory class.
    """
    violations = []
    violations.extend(validate_policy(policy))
    if not inventory:
        violations.append({"rule": "ARCH-001", "kind": "empty-scope",
                           "message": "compiled production class inventory is empty"})

    if analyzed is not None:
        analyzed_set = set(analyzed)
        coverage_scope = set(inventory)
        coverage_module = policy.get("coverage_module")
        if coverage_module and provenance:
            # Per-module runs declare dependency-module classes in the
            # inventory so cross-module targets resolve, but coverage is
            # required only for classes originating in the analyzed module.
            coverage_scope = {fqcn for fqcn in inventory
                              if provenance.get(fqcn, {}).get("module") == coverage_module}
        for fqcn in sorted(coverage_scope - analyzed_set):
            violations.append({"rule": "ARCH-001", "kind": "unanalyzed-class",
                               "source": fqcn,
                               "message": f"inventory class {fqcn} was not passed to the analyzer (coverage gap)"})
        for fqcn in sorted(analyzed_set - set(inventory)):
            violations.append({"rule": "ARCH-001", "kind": "analyzed-not-in-inventory",
                               "source": fqcn,
                               "message": f"analyzed class {fqcn} is absent from the declared inventory"})

    class_edges, unresolved = build_graph(
        inventory, jdeps_edges,
        internal_prefixes=tuple(policy.get("internal_prefixes", ("com.dungeonMaster.",))),
        expected_unresolved_prefixes=tuple(policy.get(
            "expected_unresolved_prefixes", ("java.", "javax.", "kotlin.", "jdk.", "sun.", "org.jetbrains."))))
    for item in unresolved:
        if not item.get("violation", True):
            continue
        violations.append({"rule": "ARCH-001", "kind": item["kind"],
                           "source": item["source"], "target": item["target"],
                           "message": f"{item['kind']} reference {item['source']} -> {item['target']}"})

    packages, pkg_edges, adjacency = package_graph(inventory, class_edges)
    class_counts = {}
    for pkg in packages:
        class_counts[pkg] = sum(1 for p in inventory.values() if p == pkg)

    # Classification (AUD-51-04): every compiled class must receive exactly
    # one meaningful logical classification. A class override applies only
    # to its declared class/nested family; it never implicitly classifies
    # sibling classes in the same package.
    declared = set(policy.get("packages", {}).keys())
    for pkg in packages:
        if pkg not in declared:
            violations.append({"rule": "ARCH-010", "kind": "unclassified-package",
                               "package": pkg,
                               "message": f"exact package {pkg} is not classified by the logical policy"})
    for fqcn in sorted(inventory):
        if logical_node(fqcn, inventory[fqcn], policy) is None:
            violations.append({"rule": "ARCH-010", "kind": "unclassified-class",
                               "source": fqcn, "package": inventory[fqcn],
                               "message": f"compiled class {fqcn} has no logical classification"})

    for required in policy.get("required_packages", []):
        if required not in packages:
            violations.append({"rule": "ARCH-001", "kind": "missing-scope",
                               "package": required,
                               "message": f"required package {required} has no compiled classes in scope"})

    sccs = tarjan_scc(packages, adjacency)
    nontrivial = []
    for component in sccs:
        if len(component) < 2:
            continue
        start = component[0]
        cycle = find_cycle_through(start, component, adjacency)
        entry = {
            "packages": component,
            "class_counts": {pkg: class_counts[pkg] for pkg in component},
            "cycle_path": cycle,
            "representative_edges": representative_edges(cycle, class_edges) if cycle else [],
        }
        nontrivial.append(entry)
        violations.append({
            "rule": "ARCH-001", "kind": "package-cycle",
            "packages": component,
            "cycle_path": cycle,
            "message": "forbidden package cycle: " + " -> ".join(cycle or component),
        })

    # Logical graph.
    logical_of_class = {}
    for fqcn, pkg in inventory.items():
        logical_of_class[fqcn] = logical_node(fqcn, pkg, policy)
    logical_edges = {}
    for edge in class_edges:
        src_node = logical_of_class.get(edge["source"])
        dst_node = logical_of_class.get(edge["target"])
        if src_node is None or dst_node is None or src_node == dst_node:
            continue
        key = (src_node, dst_node)
        logical_edges[key] = logical_edges.get(key, 0) + 1
    logical_edge_list = [{"from": src, "to": dst, "class_references": logical_edges[(src, dst)]}
                         for (src, dst) in sorted(logical_edges)]

    # Logical SCC analysis (AUD-51-01): run the same Tarjan algorithm on the
    # logical graph independently of the exact JVM package graph, so a cycle
    # whose classes share one physical package but distinct logical layers
    # is detected. Every hop is backed by a real class edge.
    logical_nodes = sorted({n for n in logical_of_class.values() if n is not None})
    logical_adjacency = {node: set() for node in logical_nodes}
    for (src, dst) in logical_edges:
        if src in logical_adjacency and dst in logical_adjacency:
            logical_adjacency[src].add(dst)
    logical_sccs = []
    for component in tarjan_scc(logical_nodes, logical_adjacency):
        if len(component) < 2:
            continue
        start = component[0]
        cycle = find_cycle_through(start, component, logical_adjacency)
        entry = {
            "nodes": component,
            "cycle_path": cycle,
            "representative_edges": representative_edges_logical(cycle, class_edges, logical_of_class) if cycle else [],
        }
        logical_sccs.append(entry)
        violations.append({
            "rule": "ARCH-010", "kind": "logical-cycle",
            "nodes": component,
            "cycle_path": cycle,
            "message": "forbidden logical cycle: " + " -> ".join(cycle or component),
        })

    for rule in policy.get("forbidden_logical_edges", []):
        src_node, dst_node = rule["from"], rule["to"]
        matching = [e for e in class_edges
                    if logical_of_class.get(e["source"]) == src_node
                    and logical_of_class.get(e["target"]) == dst_node]
        for edge in matching:
            violations.append({
                "rule": rule.get("rule", "ARCH-010"), "kind": "forbidden-logical-dependency",
                "from_logical": src_node, "to_logical": dst_node,
                "source": edge["source"], "target": edge["target"],
                "message": rule.get("reason", f"forbidden dependency {src_node} -> {dst_node}"),
            })

    for rule in policy.get("forbidden_class_edges", []):
        target_class = rule["to_class"]
        allowed_sources = set(rule.get("allow_from_classes", []))
        only_sources = set(rule.get("from_classes", []))
        for edge in class_edges:
            if top_level_of(edge["target"]) != target_class:
                continue
            if only_sources and top_level_of(edge["source"]) not in only_sources:
                continue
            if edge["source"] in allowed_sources or top_level_of(edge["source"]) in allowed_sources:
                continue
            if rule.get("from_package") and edge["source_package"] != rule["from_package"]:
                continue
            violations.append({
                "rule": rule.get("rule", "ARCH-010"), "kind": "forbidden-class-dependency",
                "from_logical": logical_of_class.get(edge["source"]),
                "to_logical": logical_of_class.get(edge["target"]),
                "source": edge["source"], "target": edge["target"],
                "message": rule.get("reason", f"forbidden class dependency -> {target_class}"),
            })

    violations.sort(key=lambda v: (v.get("rule", ""), v.get("kind", ""),
                                   json.dumps(v, sort_keys=True)))

    report = {
        "scanned_classes": len(inventory),
        "analyzed_classes": None if analyzed is None else len(set(analyzed)),
        "exact_packages": packages,
        "package_class_counts": class_counts,
        "exact_package_edges": pkg_edges,
        "logical_nodes": logical_nodes,
        "logical_edges": logical_edge_list,
        "sccs": nontrivial,
        "logical_sccs": logical_sccs,
        "unresolved_internal": [u for u in unresolved if u["kind"] == "unresolved-internal"],
        "unresolved_references": unresolved,
        "provenance": provenance or {},
    }
    return report, violations


def load_inventory(path):
    """Load an inventory file. Returns (inventory, provenance, errors).

    Accepted record shapes (whitespace separated):
      fqcn
      fqcn package
      fqcn package module source_set [sha256-of-classfile]
    Duplicate binary names with conflicting provenance and malformed
    records are errors (fail closed, AUD-51-02).
    """
    inventory = {}
    provenance = {}
    errors = []
    for lineno, raw in enumerate(Path(path).read_text(encoding="utf-8").splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split()
        if len(parts) == 1:
            fqcn, pkg, prov = parts[0], package_of(parts[0]), {}
        elif len(parts) == 2:
            fqcn, pkg, prov = parts[0], parts[1], {}
        elif len(parts) in (4, 5):
            fqcn, pkg = parts[0], parts[1]
            prov = {"module": parts[2], "source_set": parts[3]}
            if len(parts) == 5:
                prov["sha256"] = parts[4]
        else:
            errors.append({"rule": "ARCH-001", "kind": "malformed-inventory",
                           "message": f"inventory line {lineno} has {len(parts)} fields: {raw!r}"})
            continue
        if fqcn in inventory:
            prev = provenance.get(fqcn, {})
            if prev != prov or inventory[fqcn] != pkg:
                errors.append({"rule": "ARCH-001", "kind": "duplicate-inventory",
                               "source": fqcn,
                               "message": f"conflicting duplicate inventory record for {fqcn} at line {lineno}"})
            continue
        inventory[fqcn] = pkg
        if prov:
            provenance[fqcn] = prov
    return inventory, provenance, errors


def main(argv=None):
    parser = argparse.ArgumentParser(description="Core logical package graph analyzer")
    parser.add_argument("--jdeps", required=True, help="jdeps -verbose:class output file")
    parser.add_argument("--inventory", required=True, help="compiled class inventory (fqcn [package] per line)")
    parser.add_argument("--analyzed", help="optional coverage manifest: fqcn per line actually passed to jdeps")
    parser.add_argument("--policy", required=True, help="logical policy JSON")
    parser.add_argument("--out-dir", required=True, help="directory for machine-readable outputs")
    args = parser.parse_args(argv)

    inventory, provenance, inventory_errors = load_inventory(args.inventory)
    jdeps_edges, _archive_headers = parse_jdeps(Path(args.jdeps).read_text(encoding="utf-8", errors="replace"))
    policy = json.loads(Path(args.policy).read_text(encoding="utf-8"))
    analyzed = None
    if args.analyzed:
        analyzed = [l.strip() for l in Path(args.analyzed).read_text(encoding="utf-8").splitlines() if l.strip()]
    report, violations = analyze(inventory, jdeps_edges, policy, analyzed=analyzed, provenance=provenance)
    violations = inventory_errors + violations

    out = Path(args.out_dir)
    out.mkdir(parents=True, exist_ok=True)
    (out / "package-graph.json").write_text(
        json.dumps(report, indent=2, sort_keys=False) + "\n", encoding="utf-8")
    (out / "violations.json").write_text(
        json.dumps(violations, indent=2) + "\n", encoding="utf-8")

    class_edges, _ = build_graph(inventory, jdeps_edges)
    with (out / "class-edges.csv").open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle, lineterminator="\n")
        writer.writerow(["source_class", "source_package", "target_class", "target_package"])
        for edge in class_edges:
            writer.writerow([edge["source"], edge["source_package"], edge["target"], edge["target_package"]])

    lines = [
        "# Logical package dependency report",
        "",
        f"- Scanned compiled classes: {report['scanned_classes']}",
        f"- Exact packages: {len(report['exact_packages'])}",
        f"- Exact package edges: {len(report['exact_package_edges'])}",
        f"- Logical edges: {len(report['logical_edges'])}",
        f"- Nontrivial SCCs: {len(report['sccs'])}",
        f"- Violations: {len(violations)}",
        "",
        "## Exact package graph",
        "",
        "| From | To | Class references |",
        "|---|---|---:|",
    ]
    for edge in report["exact_package_edges"]:
        lines.append(f"| `{edge['from']}` | `{edge['to']}` | {edge['class_references']} |")
    lines += ["", "## Exact-package SCCs", ""]
    if not report["sccs"]:
        lines.append("No nontrivial exact-package strongly connected component.")
    for scc in report["sccs"]:
        lines.append(f"- Packages: {', '.join(scc['packages'])}")
        lines.append(f"  Cycle: {' -> '.join(scc['cycle_path'] or [])}")
        for rep in scc["representative_edges"]:
            lines.append(f"  Edge: `{rep['source_class']}` -> `{rep['target_class']}`")
    lines += ["", "## Logical-layer SCCs", ""]
    if not report["logical_sccs"]:
        lines.append("No nontrivial logical-layer strongly connected component.")
    for scc in report["logical_sccs"]:
        lines.append(f"- Logical nodes: {', '.join(scc['nodes'])}")
        lines.append(f"  Cycle: {' -> '.join(scc['cycle_path'] or [])}")
        for rep in scc["representative_edges"]:
            lines.append(f"  Edge: `{rep['source_class']}` -> `{rep['target_class']}`")
    lines += ["", "## Violations", ""]
    if not violations:
        lines.append("None.")
    for violation in violations:
        lines.append(f"- [{violation.get('rule')}] {violation.get('message')}")
    (out / "report.md").write_text("\n".join(lines) + "\n", encoding="utf-8")

    if violations:
        print("logicalDependencyArchitectureCheck FAILED:", file=sys.stderr)
        for violation in violations:
            print(f"  [{violation.get('rule')}] {violation.get('message')}", file=sys.stderr)
        return 1
    print(f"logicalDependencyArchitectureCheck PASS: {report['scanned_classes']} classes, "
          f"{len(report['exact_packages'])} exact packages, "
          f"{len(report['exact_package_edges'])} package edges, "
          f"0 exact SCCs, 0 logical SCCs, 0 violations.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
