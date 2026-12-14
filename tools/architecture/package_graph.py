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
    """Parse jdeps verbose:class lines into (source, target, unresolved) triples."""
    edges = []
    for line in text.splitlines():
        stripped = line.strip()
        if " -> " not in stripped:
            continue
        source, rest = stripped.split(" -> ", 1)
        target = rest.split()[0] if rest.split() else ""
        if not source or source == "not found":
            continue
        edges.append((source.strip(), target.strip()))
    return edges


def build_graph(inventory, jdeps_edges):
    """Build class edges, package edges and unresolved-internal findings.

    inventory: dict fqcn -> exact package (authoritative, derived from class files).
    Returns (class_edges, unresolved) where class_edges are dicts with src/dst/src_pkg/dst_pkg.
    External references (JDK, Kotlin stdlib, third party jars) are recorded in the
    full inventory output by the caller but excluded from the internal package graph.
    """
    class_edges = []
    unresolved = []
    seen = set()
    for source, target in jdeps_edges:
        if source not in inventory:
            continue
        if target == "not found":
            unresolved.append({"source": source, "target": target, "kind": "not-found"})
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
        elif target.startswith("com.dungeonMaster."):
            unresolved.append({"source": source, "target": target, "kind": "unresolved-internal"})
        # else: external reference, excluded from the internal package graph.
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


def logical_node(fqcn, exact_package, policy):
    overrides = policy.get("class_overrides", {})
    if fqcn in overrides:
        return overrides[fqcn]
    for prefix, node in sorted(policy.get("class_prefix_overrides", {}).items()):
        if fqcn == prefix or fqcn.startswith(prefix + "$") or fqcn.startswith(prefix + "."):
            return node
    return policy.get("packages", {}).get(exact_package)


def analyze(inventory, jdeps_edges, policy):
    """Full analysis. Returns (report_dict, violations_list)."""
    violations = []
    if not inventory:
        violations.append({"rule": "ARCH-001", "kind": "empty-scope",
                           "message": "compiled production class inventory is empty"})

    class_edges, unresolved = build_graph(inventory, jdeps_edges)
    for item in unresolved:
        violations.append({"rule": "ARCH-001", "kind": "unresolved-internal",
                           "source": item["source"], "target": item["target"],
                           "message": f"unresolved internal reference {item['source']} -> {item['target']}"})

    packages, pkg_edges, adjacency = package_graph(inventory, class_edges)
    class_counts = {}
    for pkg in packages:
        class_counts[pkg] = sum(1 for p in inventory.values() if p == pkg)

    # Classification: every exact package must be declared or reported unclassified.
    declared = set(policy.get("packages", {}).keys())
    for pkg in packages:
        if pkg not in declared:
            has_override = any(
                logical_node(fqcn, pkg, policy) is not None
                for fqcn, p in inventory.items() if p == pkg)
            if not has_override:
                violations.append({"rule": "ARCH-010", "kind": "unclassified-package",
                                   "package": pkg,
                                   "message": f"exact package {pkg} is not classified by the logical policy"})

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
        "exact_packages": packages,
        "package_class_counts": class_counts,
        "exact_package_edges": pkg_edges,
        "logical_nodes": sorted({n for n in logical_of_class.values() if n is not None}),
        "logical_edges": logical_edge_list,
        "sccs": nontrivial,
        "unresolved_internal": unresolved,
    }
    return report, violations


def load_inventory(path):
    inventory = {}
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split()
        if len(parts) == 2:
            inventory[parts[0]] = parts[1]
        else:
            inventory[line] = package_of(line)
    return inventory


def main(argv=None):
    parser = argparse.ArgumentParser(description="Core logical package graph analyzer")
    parser.add_argument("--jdeps", required=True, help="jdeps -verbose:class output file")
    parser.add_argument("--inventory", required=True, help="compiled class inventory (fqcn [package] per line)")
    parser.add_argument("--policy", required=True, help="logical policy JSON")
    parser.add_argument("--out-dir", required=True, help="directory for machine-readable outputs")
    args = parser.parse_args(argv)

    inventory = load_inventory(args.inventory)
    jdeps_edges = parse_jdeps(Path(args.jdeps).read_text(encoding="utf-8", errors="replace"))
    policy = json.loads(Path(args.policy).read_text(encoding="utf-8"))
    report, violations = analyze(inventory, jdeps_edges, policy)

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
    lines += ["", "## SCCs", ""]
    if not report["sccs"]:
        lines.append("No nontrivial strongly connected component.")
    for scc in report["sccs"]:
        lines.append(f"- Packages: {', '.join(scc['packages'])}")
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
          f"{len(report['exact_package_edges'])} package edges, 0 SCCs, 0 violations.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
