#!/usr/bin/env python3
"""Module resolution and repository-layout architecture checks.

Shared enforcement for ARCH-004/012/016/018/019 (resolved Gradle component
graphs) and ARCH-022 (repository root layout). The root Gradle build writes
a components JSON document from actual configuration resolution and invokes
this tool; isolated Gradle fixture projects write the same JSON shape from
the same Gradle resolution API and are evaluated by the same code path.

Exit status is 1 on any violation, 0 otherwise. Findings are JSON objects
printed one per line.
"""

import argparse
import json
import sys
from pathlib import Path


def check_components(document, policy):
    violations = []
    module = document.get("module", "")
    allowed = policy.get("modules", {}).get(module)
    if allowed is None:
        violations.append({"rule": "ARCH-019", "kind": "unknown-module",
                           "message": f"module {module!r} is not declared in the module policy"})
        allowed = []
    for project_path in document.get("resolved_projects", []):
        name = project_path.lstrip(":")
        if name and name != module and name not in allowed:
            violations.append({
                "rule": "ARCH-019", "kind": "forbidden-resolved-project",
                "module": module, "target": name,
                "message": f"ARCH-019 module :{module} resolves forbidden project :{name} "
                           f"(allowed: {allowed}); production must not depend on research/test/adapter modules outside the declared direction",
            })
    test_groups = set(policy.get("test_only_groups", []))
    graphics_groups = set(policy.get("graphics_groups", []))
    for component in document.get("resolved_modules", []):
        group = component.get("group", "")
        name = component.get("name", "")
        if group in test_groups:
            violations.append({
                "rule": "ARCH-012", "kind": "test-only-artifact-on-production-classpath",
                "module": module, "target": f"{group}:{name}",
                "message": f"ARCH-012 test-only artifact {group}:{name} is present on the production classpath of :{module}",
            })
        if document.get("graphics_free") and group in graphics_groups:
            violations.append({
                "rule": "ARCH-016", "kind": "graphics-artifact-on-graphics-free-classpath",
                "module": module, "target": f"{group}:{name}",
                "message": f"ARCH-016 graphics artifact {group}:{name} is present on the graphics-free classpath of :{module}",
            })
    return violations


def check_layout(root, policy):
    allowed = set(policy.get("root_entries", []))
    violations = []
    child = Path(root)
    if not child.is_dir():
        return [{"rule": "ARCH-022", "kind": "missing-root",
                 "message": f"repository root {root} does not exist or is not a directory"}]
    for entry in sorted(child.iterdir(), key=lambda p: p.name):
        if entry.name == ".DS_Store":
            continue
        if entry.name not in allowed:
            violations.append({
                "rule": "ARCH-022", "kind": "unclassified-root-entry",
                "target": entry.name,
                "message": f"ARCH-022 unclassified repository root entry {entry.name!r}",
            })
    return violations


def main(argv=None):
    parser = argparse.ArgumentParser(description="Module resolution and root layout checks")
    parser.add_argument("--policy", required=True, help="module policy JSON")
    parser.add_argument("--input", help="components JSON (module resolution mode)")
    parser.add_argument("--layout", help="directory to check (root layout mode)")
    args = parser.parse_args(argv)

    policy = json.loads(Path(args.policy).read_text(encoding="utf-8"))
    if args.input:
        document = json.loads(Path(args.input).read_text(encoding="utf-8"))
        violations = check_components(document, policy)
        label = f"module-resolution :{document.get('module', '?')}"
    elif args.layout:
        violations = check_layout(args.layout, policy)
        label = "root-layout"
    else:
        parser.error("either --input or --layout is required")
    for violation in violations:
        print(json.dumps(violation, sort_keys=True))
    print(f"{label}: {len(violations)} violations")
    return 1 if violations else 0


if __name__ == "__main__":
    sys.exit(main())
