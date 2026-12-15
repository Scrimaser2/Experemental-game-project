#!/usr/bin/env python3
"""Classfile-level architecture checks (ARCH-003/009/012/015/017/025).

Parses JVM class files directly (constant-pool member references, Code
attributes with per-method instruction attribution, CONSTANT_Class entries,
annotation/exception type references, field and method descriptors, generic
Signature attributes, access flags) so that the checks are member-aware
instead of depending on `javap` text layout.

Every check is driven by a small JSON policy file supplied by the Gradle
task that selects the scope; the same tool and policy machinery evaluate
production classes and compiled negative/positive fixtures.

Exit status is 1 when any violation is found (or the scope/policy/fixture
input is empty, malformed or otherwise invalid), 0 otherwise. Findings are
JSON-lines on stdout and are also written to --out when supplied.
"""

import argparse
import hashlib
import json
import re
import struct
import sys
from pathlib import Path

# Access flags
ACC_PUBLIC = 0x0001
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
ACC_SYNTHETIC = 0x1000

PRIMITIVE_DESCRIPTORS = set("BCDFIJSZ")


def normalize_class_name(name):
    """Normalize a CONSTANT_Class internal name to a plain internal name.

    Array class constants use descriptor form ([Lcom/foo/; or [I); relevant
    boundary targets are the component types.
    """
    name = name or ""
    while name.startswith("["):
        name = name[1:]
    if name.startswith("L") and name.endswith(";"):
        name = name[1:-1]
    return name


def walk_code(code):
    """Yield (offset, opcode, cp_index) for reference-bearing instructions.

    cp_index is the constant-pool index operand for ldc/ldc_w/ldc2_w,
    field/method/interface member references, invokedynamic, new, anewarray,
    multianewarray, checkcast and instanceof instructions; None otherwise.
    Malformed/truncated code raises ValueError (fail closed).
    """
    pos = 0
    n = len(code)
    while pos < n:
        offset = pos
        opcode = code[pos]
        cp_index = None
        if opcode in (0xAA, 0xAB):  # tableswitch / lookupswitch
            pad = (4 - ((pos + 1) % 4)) % 4
            p = pos + 1 + pad
            if opcode == 0xAA:
                if p + 12 > n:
                    raise ValueError("truncated tableswitch")
                low, high = struct.unpack_from(">ii", code, p + 4)
                count = high - low + 1
                if count < 0:
                    raise ValueError("invalid tableswitch range")
                pos = p + 12 + 4 * count
            else:
                if p + 8 > n:
                    raise ValueError("truncated lookupswitch")
                (npairs,) = struct.unpack_from(">i", code, p + 4)
                if npairs < 0:
                    raise ValueError("invalid lookupswitch")
                pos = p + 8 + 8 * npairs
            if pos > n:
                raise ValueError("switch runs past code end")
            yield offset, opcode, None
            continue
        if opcode == 0xC4:  # wide
            if pos + 1 >= n:
                raise ValueError("truncated wide")
            modified = code[pos + 1]
            length = 4 if modified != 0x84 else 6  # iinc carries a constant
            if pos + length > n:
                raise ValueError("truncated wide instruction")
            pos += length
            yield offset, opcode, None
            continue
        length = 1 + _operand_length(opcode)
        if pos + length > n:
            raise ValueError(f"truncated instruction at {pos}")
        if opcode == 0x12:  # ldc
            cp_index = code[pos + 1]
        elif opcode in (0x13, 0x14, 0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xB8,
                        0xB9, 0xBA, 0xBB, 0xBD, 0xC0, 0xC1, 0xC5):
            (cp_index,) = struct.unpack_from(">H", code, pos + 1)
        pos += length
        yield offset, opcode, cp_index


def _operand_length(opcode):
    if opcode in (0x10, 0x12, 0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38,
                  0x39, 0x3A, 0xA9, 0xBC):
        return 1
    if opcode == 0x84:  # iinc: index + constant
        return 2
    if opcode in (0x11, 0x13, 0x14, 0x99, 0x9A, 0x9B, 0x9C, 0x9D, 0x9E, 0x9F,
                  0xA0, 0xA1, 0xA2, 0xA3, 0xA4, 0xA5, 0xA6, 0xA7, 0xA8,
                  0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xB8, 0xBB, 0xBD, 0xC0,
                  0xC1, 0xC6, 0xC7):
        return 2
    if opcode == 0xC5:  # multianewarray: index + dimensions
        return 3
    if opcode in (0xB9, 0xBA, 0xC8, 0xC9):  # invokeinterface/dynamic, goto_w, jsr_w
        return 4
    if 0x00 <= opcode <= 0x0F or 0x1A <= opcode <= 0x35 or 0x3B <= opcode <= 0x56 \
            or 0x57 <= opcode <= 0x83 or 0x85 <= opcode <= 0x98 \
            or 0xAC <= opcode <= 0xB1 or opcode in (0xBE, 0xBF, 0xC2, 0xC3):
        return 0
    raise ValueError(f"unknown opcode 0x{opcode:02x}")


class ClassFile:
    def __init__(self, path):
        self.path = str(path)
        data = Path(path).read_bytes()
        if len(data) < 10 or data[:4] != b"\xca\xfe\xba\xbe":
            raise ValueError(f"not a class file: {path}")
        self.data = data
        self.content_hash = hashlib.sha256(data).hexdigest()
        pos = 8  # magic + minor + major
        (cp_count,) = struct.unpack_from(">H", data, pos)
        pos += 2
        self.utf8 = {}
        self.classes = {}  # cp index -> internal name (raw, may be array form)
        self.refs = []  # (kind, owner_internal, name, descriptor) class-level CP member refs
        self._cp_raw = {}
        i = 1
        while i < cp_count:
            tag = data[pos]
            pos += 1
            if tag == 1:
                (length,) = struct.unpack_from(">H", data, pos)
                pos += 2
                self.utf8[i] = data[pos:pos + length].decode("utf-8", "replace")
                pos += length
            elif tag in (7, 8, 16, 19, 20):
                (idx,) = struct.unpack_from(">H", data, pos)
                pos += 2
                self._cp_raw[i] = (tag, idx)
                if tag == 7:
                    self.classes[i] = idx
            elif tag in (9, 10, 11, 12, 17, 18):
                a, b = struct.unpack_from(">HH", data, pos)
                pos += 4
                self._cp_raw[i] = (tag, a, b)
            elif tag == 15:
                ref_kind = data[pos]
                (ref_idx,) = struct.unpack_from(">H", data, pos + 1)
                pos += 3
                self._cp_raw[i] = (tag, ref_kind, ref_idx)
            elif tag in (3, 4):
                pos += 4
                self._cp_raw[i] = (tag,)
            elif tag in (5, 6):
                pos += 8
                self._cp_raw[i] = (tag,)
                i += 1  # long/double occupy two slots
            else:
                raise ValueError(f"unknown constant pool tag {tag} in {path} at {i}")
            i += 1
        # Resolve class names and member references.
        for idx in self.classes:
            self.classes[idx] = self.utf8.get(self.classes[idx], "")
        for idx, entry in self._cp_raw.items():
            if entry[0] in (9, 10, 11):
                _, class_idx, nat_idx = entry
                owner = self.classes.get(class_idx, "")
                name, desc = self._nat(nat_idx)
                kind = {9: "field", 10: "method", 11: "interface-method"}[entry[0]]
                self.refs.append((kind, owner, name, desc))
                self._cp_raw[idx] = (entry[0], owner, name, desc)
        (self.access, self.this_class, self.super_class) = struct.unpack_from(">HHH", data, pos)
        pos += 6
        (iface_count,) = struct.unpack_from(">H", data, pos)
        pos += 2
        self.interfaces = []
        for _ in range(iface_count):
            (iface_idx,) = struct.unpack_from(">H", data, pos)
            pos += 2
            self.interfaces.append(iface_idx)
        self.fqcn = self.classes.get(self.this_class, "").replace("/", ".")
        self.fields = []
        pos = self._members(data, pos, "field")
        self.methods = []
        pos = self._members(data, pos, "method")
        self.class_signature = None
        self.class_annotation_types = []
        self.bootstraps = []  # (bootstrap_method_handle_cp_index, [arg cp indices])
        (attr_count,) = struct.unpack_from(">H", data, pos)
        pos += 2
        for _ in range(attr_count):
            name_idx, length = struct.unpack_from(">HI", data, pos)
            pos += 6
            attr_name = self.utf8.get(name_idx)
            if attr_name == "Signature":
                (sig_idx,) = struct.unpack_from(">H", data, pos)
                self.class_signature = self.utf8.get(sig_idx)
            elif attr_name in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
                self.class_annotation_types.extend(self._annotation_types(data, pos, pos + length))
            elif attr_name == "BootstrapMethods":
                self.bootstraps = self._parse_bootstraps(data, pos)
            pos += length
        self._resolve_method_code_refs()
        # Aggregate class-reference inventory: every CONSTANT_Class entry
        # (normalized), thrown-exception types and annotation types.
        class_refs = set()
        for raw in self.classes.values():
            normalized = normalize_class_name(raw)
            if normalized:
                class_refs.add(normalized)
        for member in self.fields + self.methods:
            class_refs.update(member.get("exception_types", []))
            class_refs.update(member.get("annotation_types", []))
        class_refs.update(self.class_annotation_types)
        self.class_refs = sorted(class_refs)

    def _nat(self, nat_idx):
        entry = self._cp_raw.get(nat_idx)
        if not entry or entry[0] != 12:
            return "", ""
        _, name_idx, desc_idx = entry
        return self.utf8.get(name_idx, ""), self.utf8.get(desc_idx, "")

    def _parse_bootstraps(self, data, pos):
        (count,) = struct.unpack_from(">H", data, pos)
        pos += 2
        entries = []
        for _ in range(count):
            (bootstrap_ref,) = struct.unpack_from(">H", data, pos)
            pos += 2
            (num_args,) = struct.unpack_from(">H", data, pos)
            pos += 2
            args = []
            for _ in range(num_args):
                (arg_idx,) = struct.unpack_from(">H", data, pos)
                pos += 2
                args.append(arg_idx)
            entries.append((bootstrap_ref, args))
        return entries

    def _annotation_types(self, data, pos, end):
        types = []

        def read_value(p):
            if p >= end:
                raise ValueError("truncated annotation element")
            tag = chr(data[p])
            p += 1
            if tag in "BCDFIJSZs":
                if p + 2 > end:
                    raise ValueError("truncated annotation constant")
                return p + 2
            if tag == "e":
                if p + 4 > end:
                    raise ValueError("truncated annotation enum")
                (type_idx,) = struct.unpack_from(">H", data, p)
                types.extend(descriptor_types(self.utf8.get(type_idx, "")))
                return p + 4
            if tag == "c":
                if p + 2 > end:
                    raise ValueError("truncated annotation class")
                (class_idx,) = struct.unpack_from(">H", data, p)
                name = normalize_class_name(self.classes.get(class_idx, ""))
                if name:
                    types.append(name)
                return p + 2
            if tag == "@":
                return read_annotation(p)
            if tag == "[":
                if p + 2 > end:
                    raise ValueError("truncated annotation array")
                (count,) = struct.unpack_from(">H", data, p)
                p += 2
                for _ in range(count):
                    p = read_value(p)
                return p
            raise ValueError(f"unknown annotation element tag {tag!r}")

        def read_annotation(p):
            if p + 4 > end:
                raise ValueError("truncated annotation")
            type_idx, num_pairs = struct.unpack_from(">HH", data, p)
            p += 4
            types.extend(descriptor_types(self.utf8.get(type_idx, "")))
            for _ in range(num_pairs):
                if p + 2 > end:
                    raise ValueError("truncated annotation pair")
                p += 2  # element name index
                p = read_value(p)
            return p

        (count,) = struct.unpack_from(">H", data, pos)
        p = pos + 2
        for _ in range(count):
            p = read_annotation(p)
        return types

    def _members(self, data, pos, kind):
        (count,) = struct.unpack_from(">H", data, pos)
        pos += 2
        out = self.fields if kind == "field" else self.methods
        for _ in range(count):
            access, name_idx, desc_idx, attr_count = struct.unpack_from(">HHHH", data, pos)
            pos += 8
            signature = None
            code = None
            exception_types = []
            annotation_types = []
            for _ in range(attr_count):
                aname_idx, length = struct.unpack_from(">HI", data, pos)
                pos += 6
                attr_name = self.utf8.get(aname_idx)
                if attr_name == "Signature":
                    (sig_idx,) = struct.unpack_from(">H", data, pos)
                    signature = self.utf8.get(sig_idx)
                elif attr_name == "Code" and kind == "method":
                    # max_stack, max_locals, code_length, code, ...
                    (code_length,) = struct.unpack_from(">I", data, pos + 4)
                    code = data[pos + 8:pos + 8 + code_length]
                elif attr_name == "Exceptions" and kind == "method":
                    (exc_count,) = struct.unpack_from(">H", data, pos)
                    p = pos + 2
                    for _ in range(exc_count):
                        (exc_idx,) = struct.unpack_from(">H", data, p)
                        p += 2
                        name = normalize_class_name(self.classes.get(exc_idx, ""))
                        if name:
                            exception_types.append(name)
                elif attr_name in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
                    annotation_types.extend(self._annotation_types(data, pos, pos + length))
                pos += length
            out.append({
                "access": access, "name": self.utf8.get(name_idx, ""),
                "descriptor": self.utf8.get(desc_idx, ""), "signature": signature,
                "code": code, "exception_types": exception_types,
                "annotation_types": annotation_types,
            })
        return pos

    def _handle_member_ref(self, handle_cp):
        entry = self._cp_raw.get(handle_cp)
        if not entry or entry[0] != 15:
            return None
        _, _ref_kind, ref_idx = entry
        ref_entry = self._cp_raw.get(ref_idx)
        if ref_entry and ref_entry[0] in (9, 10, 11):
            kind = {9: "field", 10: "method", 11: "interface-method"}[ref_entry[0]]
            return (kind, ref_entry[1], ref_entry[2], ref_entry[3])
        return None

    def _cp_member_and_class_refs(self, cp_index, seen_bootstraps=None):
        """Resolve a CP index used by an instruction to member/class refs."""
        member_refs = []
        class_refs = []
        entry = self._cp_raw.get(cp_index)
        if entry is None:
            raise ValueError(f"instruction references missing CP index {cp_index} in {self.path}")
        tag = entry[0]
        if tag in (9, 10, 11):
            kind = {9: "field", 10: "method", 11: "interface-method"}[tag]
            member_refs.append((kind, entry[1], entry[2], entry[3]))
        elif tag == 7:
            name = normalize_class_name(self.classes.get(cp_index, ""))
            if name:
                class_refs.append(name)
        elif tag == 15:
            ref = self._handle_member_ref(cp_index)
            if ref:
                member_refs.append(ref)
        elif tag == 16:  # MethodType: descriptor types only
            for t in descriptor_types(self.utf8.get(entry[1], "")):
                class_refs.append(t)
        elif tag in (17, 18):  # Dynamic / InvokeDynamic
            if seen_bootstraps is None:
                seen_bootstraps = set()
            bootstrap_idx = entry[1]
            if bootstrap_idx not in seen_bootstraps:
                seen_bootstraps.add(bootstrap_idx)
                if bootstrap_idx < len(self.bootstraps):
                    handle_idx, arg_idxs = self.bootstraps[bootstrap_idx]
                    ref = self._handle_member_ref(handle_idx)
                    if ref:
                        member_refs.append(ref)
                    for arg_idx in arg_idxs:
                        m, c = self._cp_member_and_class_refs(arg_idx, seen_bootstraps)
                        member_refs.extend(m)
                        class_refs.extend(c)
        return member_refs, class_refs

    def _resolve_method_code_refs(self):
        for method in self.methods:
            member_refs = []
            class_refs = []
            code = method.get("code")
            if code is not None:
                for _offset, _opcode, cp_index in walk_code(code):
                    if cp_index is None:
                        continue
                    m, c = self._cp_member_and_class_refs(cp_index)
                    member_refs.extend(m)
                    class_refs.extend(c)
            method["member_refs"] = member_refs
            method["class_refs"] = class_refs

    def bootstrap_member_refs(self):
        refs = []
        for handle_idx, arg_idxs in self.bootstraps:
            ref = self._handle_member_ref(handle_idx)
            if ref:
                refs.append(ref)
            for arg_idx in arg_idxs:
                m, _c = self._cp_member_and_class_refs(arg_idx)
                refs.extend(m)
        return refs


def dotted(internal_name):
    return internal_name.replace("/", ".")


def descriptor_types(descriptor):
    """Internal names of object/array component types in a descriptor."""
    return re.findall(r"L([^;]+);", descriptor or "")


def signature_types(signature):
    # Generic signatures nest type arguments: Lowner<...Ltarget<...;>;>; —
    # an internal name ends at '<' or ';', not at the first ';' in the text.
    return re.findall(r"L([A-Za-z0-9_/$]+)[;<]", signature or "")


def package_of(fqcn):
    return fqcn.rsplit(".", 1)[0] if "." in fqcn else ""


def top_level_of(fqcn):
    return fqcn.split("$", 1)[0]


def scan_classes(files):
    classes = []
    errors = []
    seen = {}  # fqcn -> (path, hash)
    for f in files:
        try:
            cls = ClassFile(f)
        except Exception as exc:  # malformed input must fail closed
            errors.append({"kind": "malformed-classfile", "path": str(f), "message": str(exc)})
            continue
        prior = seen.get(cls.fqcn)
        if prior is not None:
            prior_path, prior_hash = prior
            if prior_hash == cls.content_hash:
                continue  # identical duplicate (overlapping roots) is deduplicated
            errors.append({
                "kind": "duplicate-binary-identity", "path": str(f),
                "message": f"conflicting binary identity {cls.fqcn}: {prior_path} and {f} "
                           f"have different content hashes",
            })
            continue
        seen[cls.fqcn] = (str(f), cls.content_hash)
        classes.append(cls)
    return classes, errors


# ---------------------------------------------------------------------------
# ARCH-015 deterministic kernel inputs
# ---------------------------------------------------------------------------

def _attributed_member_refs(cls):
    """(source_method_name, source_method_descriptor, kind, owner, name, desc).

    Includes Code-attributed references, bootstrap-method references and any
    remaining constant-pool member references (attributed to
    <unattributed-constant-pool> so they still fail closed).
    """
    out = []
    attributed = set()
    for method in cls.methods:
        for kind, owner, name, desc in method.get("member_refs", []):
            key = (kind, owner, name, desc)
            attributed.add(key)
            out.append((method["name"], method["descriptor"], kind, owner, name, desc))
    for kind, owner, name, desc in cls.bootstrap_member_refs():
        key = (kind, owner, name, desc)
        if key not in attributed:
            attributed.add(key)
            out.append(("<bootstrap-methods>", "", kind, owner, name, desc))
    for kind, owner, name, desc in cls.refs:
        key = (kind, owner, name, desc)
        if key not in attributed:
            attributed.add(key)
            out.append(("<unattributed-constant-pool>", "", kind, owner, name, desc))
    return out


def check_deterministic(classes, policy, require_allowlist_consumed=False):
    violations = []
    forbidden = policy.get("forbidden_refs", [])
    # Each entry: {"owner": internal, "name": ..., "descriptor": ... optional,
    #              "kind": "always"|"nanoTime", "rule": ..., "reason": ...}
    # nano_time_allowed_sites: [{"owner": fqcn, "method": name, "descriptor": desc}]
    # Exemption applies only to the exact originating method (bytecode Code
    # attribution), never class-wide.
    nano_sites = {(s["owner"], s["method"], s["descriptor"])
                  for s in policy.get("nano_time_allowed_sites", [])}
    mutable_policy = policy.get("mutable_globals", {})
    field_allowlist = {(a["owner"], a["field"], a["descriptor"])
                       for a in mutable_policy.get("field_allowlist", [])}
    used_allowlist = set()
    for cls in classes:
        seen_keys = set()
        for method_name, method_desc, kind, owner, name, desc in _attributed_member_refs(cls):
            for entry in forbidden:
                if owner != entry["owner"]:
                    continue
                if entry.get("name") not in (None, "*", name):
                    continue
                if entry.get("descriptor") and entry["descriptor"] != desc:
                    continue
                if entry.get("kind") == "nanoTime" and \
                        (cls.fqcn, method_name, method_desc) in nano_sites:
                    continue
                dedupe_key = (method_name, method_desc, kind, owner, name, desc, entry.get("reason", ""))
                if dedupe_key in seen_keys:
                    continue
                seen_keys.add(dedupe_key)
                violations.append({
                    "rule": entry.get("rule", "ARCH-015"), "kind": "nondeterministic-input",
                    "source_class": cls.fqcn, "target": f"{dotted(owner)}.{name}{desc}",
                    "source_member": f"{method_name}:{method_desc}",
                    "reference_kind": kind,
                    "message": f"ARCH-015 deterministic kernel {cls.fqcn} references "
                               f"{entry.get('reason', 'nondeterministic input')} {dotted(owner)}.{name}{desc} "
                               f"(originating method {cls.fqcn}.{method_name}{method_desc})",
                })
        if mutable_policy:
            own_internal = cls.classes.get(cls.this_class, "")
            for field in cls.fields:
                access = field["access"]
                if access & ACC_SYNTHETIC:
                    continue
                if (access & ACC_STATIC) and not (access & ACC_FINAL):
                    violations.append({
                        "rule": "ARCH-015", "kind": "mutable-static-field",
                        "source_class": cls.fqcn,
                        "target": f"{cls.fqcn}.{field['name']}:{field['descriptor']}",
                        "message": f"ARCH-015 kernel class {cls.fqcn} declares mutable static field "
                                   f"{field['name']}:{field['descriptor']}",
                    })
                elif mutable_policy.get("reject_static_final_reference_fields") \
                        and (access & ACC_STATIC) and (access & ACC_FINAL):
                    desc = field["descriptor"]
                    if desc in PRIMITIVE_DESCRIPTORS or desc == "Ljava/lang/String;":
                        continue
                    types = descriptor_types(desc)
                    # Principled carve-outs: a field of the class's own type
                    # (enum constants, object INSTANCE singletons) and the
                    # class's own Companion instance are not reachable
                    # mutable globals beyond the singleton itself.
                    if types and all(t == own_internal for t in types) \
                            and not desc.startswith("["):
                        continue
                    if types == [own_internal + "$Companion"] and not desc.startswith("["):
                        continue
                    exact = (cls.fqcn, field["name"], desc)
                    if exact in field_allowlist:
                        used_allowlist.add(exact)
                        continue
                    violations.append({
                        "rule": "ARCH-015", "kind": "static-final-reference-global",
                        "source_class": cls.fqcn,
                        "target": f"{cls.fqcn}.{field['name']}:{field['descriptor']}",
                        "message": f"ARCH-015 kernel class {cls.fqcn} declares static final reference "
                                   f"global {field['name']}:{field['descriptor']} without an exact "
                                   f"field-level ownership record",
                    })
    # Stale exemptions are scope-relative: only a scan that claims complete
    # production-scope coverage (Gradle passes --require-allowlist-consumed
    # for the production kernel scope) may demand that every record matched.
    for owner, field_name, descriptor in sorted(field_allowlist - used_allowlist) \
            if require_allowlist_consumed else []:
        violations.append({
            "rule": "ARCH-015", "kind": "stale-mutable-global-allowlist-entry",
            "source_class": owner,
            "target": f"{owner}.{field_name}:{descriptor}",
            "message": f"ARCH-015 mutable-global allowlist entry {owner}.{field_name}:{descriptor} "
                       f"matched no scanned class field (stale exemption)",
        })
    return violations


def _this_name(self):
    return self.classes.get(self.this_class, "")


ClassFile.this_class_name = _this_name


# ---------------------------------------------------------------------------
# ARCH-009 internal implementation API boundaries + signature leakage
# ---------------------------------------------------------------------------

def declared_type_refs(cls):
    """Type references from declared members/superclass/interfaces/signatures.

    A field of a protected type creates no constant-pool member reference
    unless it is accessed, so boundary checks must also consider the types
    named in member descriptors and generic signatures (as jdeps does).
    """
    out = []
    super_name = cls.classes.get(cls.super_class, "")
    if super_name:
        out.append((super_name, "<superclass>"))
    for iface_idx in getattr(cls, "interfaces", []):
        name = cls.classes.get(iface_idx, "")
        if name:
            out.append((name, "<interface>"))
    for internal in signature_types(cls.class_signature):
        out.append((internal, "<class-signature>"))
    for internal in getattr(cls, "class_annotation_types", []):
        out.append((internal, "<class-annotation>"))
    for member in cls.fields + cls.methods:
        for internal in descriptor_types(member["descriptor"]) + signature_types(member["signature"]):
            out.append((internal, f"{member['name']}:{member['descriptor']}"))
        for internal in member.get("annotation_types", []):
            out.append((internal, f"{member['name']}:<annotation>"))
        for internal in member.get("exception_types", []):
            out.append((internal, f"{member['name']}:<throws>"))
    return out


def class_refs_of(cls):
    """CONSTANT_Class-only references (class literals, casts, type tests,
    array component types) with no member invocation."""
    return [("class", internal, "<class-reference>", "") for internal in cls.class_refs]


def _target_matches(target, targets, prefixes):
    """A protected target matches when it is listed exactly, when its
    top-level owner is listed (any nested type of a listed top-level type),
    or when it is a nested descendant of a listed type. Package prefixes
    match on the full binary name."""
    target_set = set(targets)
    if target in target_set or top_level_of(target) in target_set:
        return True
    if any(target.startswith(p) for p in prefixes):
        return True
    return any(target.startswith(t + "$") for t in target_set)


def check_internal_boundaries(classes, policy):
    violations = []
    rules = policy.get("protected_rules", [])
    seen_findings = set()
    for cls in classes:
        src_pkg = package_of(cls.fqcn)
        src_top = top_level_of(cls.fqcn)
        all_refs = [(kind, owner, name, desc) for kind, owner, name, desc in cls.refs]
        all_refs += [("type", owner, member, "") for owner, member in declared_type_refs(cls)]
        all_refs += class_refs_of(cls)
        for kind, owner, name, desc in all_refs:
            target = dotted(owner)
            for rule in rules:
                targets = rule.get("target_classes", [])
                prefixes = rule.get("target_package_prefixes", [])
                excluded_targets = set(rule.get("exclude_target_classes", []))
                if top_level_of(target) in excluded_targets:
                    continue
                if not _target_matches(target, targets, prefixes):
                    continue
                if top_level_of(target) in set(rule.get("allowed_target_owners", [])):
                    continue
                if src_top in rule.get("forbidden_source_classes", []):
                    violations.append({
                        "rule": rule.get("rule", "ARCH-009"), "kind": "internal-boundary-access",
                        "source_class": cls.fqcn, "target": target,
                        "member": f"{name}{desc}", "reference_kind": kind,
                        "message": f"[{rule.get('rule','ARCH-009')}] {cls.fqcn} accesses protected "
                                   f"implementation {target}.{name}{desc} ({rule.get('reason', 'internal implementation boundary')})",
                    })
                    continue
                if rule.get("exclude_classes") and src_top in rule["exclude_classes"]:
                    continue
                if package_of(target) == src_pkg and rule.get("allow_same_package", True):
                    continue
                allowed_pkgs = rule.get("allowed_source_packages", [])
                allowed_classes = set(rule.get("allowed_source_classes", []))
                in_allowed_pkg = any(src_pkg == p or src_pkg.startswith(p + ".") for p in allowed_pkgs)
                if in_allowed_pkg or src_top in allowed_classes:
                    continue
                violations.append({
                    "rule": rule.get("rule", "ARCH-009"), "kind": "internal-boundary-access",
                    "source_class": cls.fqcn, "target": target,
                    "member": f"{name}{desc}", "reference_kind": kind,
                    "message": f"[{rule.get('rule','ARCH-009')}] {cls.fqcn} accesses protected "
                               f"implementation {target}.{name}{desc} outside its owning scope "
                               f"({rule.get('reason', 'internal implementation boundary')})",
                })
        # Public signature leakage: a public member of a non-protected class
        # must not expose a protected implementation type in its descriptor
        # or generic signature.
        for rule in rules:
            if not rule.get("check_public_signatures"):
                continue
            targets = set(rule.get("target_classes", []))
            prefixes = rule.get("target_package_prefixes", [])
            excluded = set(rule.get("exclude_target_classes", []))
            def exposed(internal):
                t = dotted(internal)
                if top_level_of(t) in excluded:
                    return False
                return _target_matches(t, targets, prefixes)
            members = [(m["name"], m["descriptor"], m["signature"]) for m in cls.fields if m["access"] & ACC_PUBLIC]
            members += [(m["name"], m["descriptor"], m["signature"]) for m in cls.methods if m["access"] & ACC_PUBLIC]
            # Only documented public entrypoints (classes outside the
            # protected family itself) can leak a protected type: members of
            # protected implementation classes referencing their own family
            # are intra-boundary collaboration, not leakage (Kotlin internal
            # classes are JVM-public, so self-family signatures are normal).
            src_is_protected = _target_matches(cls.fqcn, targets, prefixes) \
                and top_level_of(cls.fqcn) not in excluded
            # Signatures *within* the owning collaboration are internal
            # wiring, not leakage; leakage is exposure to a class outside
            # the owning scope. Forbidden publication sources are checked
            # by the reference rule above and by this signature rule.
            src_in_owner_scope = any(
                package_of(cls.fqcn) == p or package_of(cls.fqcn).startswith(p + ".")
                for p in rule.get("allowed_source_packages", [])) \
                and top_level_of(cls.fqcn) not in rule.get("forbidden_source_classes", [])
            if src_is_protected or src_in_owner_scope:
                continue
            for mname, desc, sig in members:
                for internal in descriptor_types(desc) + signature_types(sig):
                    if exposed(internal) and dotted(internal) != cls.fqcn:
                        violations.append({
                            "rule": rule.get("rule", "ARCH-009"), "kind": "internal-signature-leakage",
                            "source_class": cls.fqcn, "target": dotted(internal),
                            "member": f"{mname}:{desc}",
                            "message": f"[{rule.get('rule','ARCH-009')}] public member {cls.fqcn}.{mname} "
                                       f"exposes protected implementation type {dotted(internal)}",
                        })
            if cls.class_signature:
                for internal in signature_types(cls.class_signature):
                    if exposed(internal) and dotted(internal) != cls.fqcn:
                        violations.append({
                            "rule": rule.get("rule", "ARCH-009"), "kind": "internal-signature-leakage",
                            "source_class": cls.fqcn, "target": dotted(internal),
                            "member": "<class-signature>",
                            "message": f"[{rule.get('rule','ARCH-009')}] class signature of {cls.fqcn} "
                                       f"exposes protected implementation type {dotted(internal)}",
                        })
    unique = []
    for v in violations:
        key = (v.get("rule"), v.get("kind"), v.get("source_class"), v.get("target"), v.get("member"))
        if key not in seen_findings:
            seen_findings.add(key)
            unique.append(v)
    return unique


# ---------------------------------------------------------------------------
# ARCH-012 production excludes test helpers
# ---------------------------------------------------------------------------

def check_test_isolation(classes, forbidden_targets):
    violations = []
    forbidden = set(forbidden_targets)
    forbidden_top = {top_level_of(t) for t in forbidden}
    for cls in classes:
        refs = [(kind, owner, name, desc) for kind, owner, name, desc in cls.refs]
        refs += [("type", owner, member, "") for owner, member in declared_type_refs(cls)]
        refs += class_refs_of(cls)
        seen_keys = set()
        for kind, owner, name, desc in refs:
            target = dotted(owner)
            if target in forbidden or top_level_of(target) in forbidden_top:
                key = (target, f"{name}{desc}")
                if key in seen_keys:
                    continue
                seen_keys.add(key)
                violations.append({
                    "rule": "ARCH-012", "kind": "test-helper-reference",
                    "source_class": cls.fqcn, "target": target, "member": f"{name}{desc}",
                    "reference_kind": kind,
                    "message": f"ARCH-012 production class {cls.fqcn} references test/verification-only "
                               f"class {target}.{name}{desc}",
                })
    return violations


# ---------------------------------------------------------------------------
# ARCH-003/017/025 public signature platform leakage
# ---------------------------------------------------------------------------

def check_public_signatures(classes, policy):
    violations = []
    prefixes = policy.get("forbidden_type_prefixes", [])
    for cls in classes:
        for member_kind, members in (("field", cls.fields), ("method", cls.methods)):
            for m in members:
                if not (m["access"] & ACC_PUBLIC):
                    continue
                seen = set()
                exposed_types = descriptor_types(m["descriptor"]) + signature_types(m["signature"]) \
                    + list(m.get("annotation_types", []))
                for internal in exposed_types:
                    t = dotted(internal)
                    if t in seen:
                        continue
                    seen.add(t)
                    if any(t.startswith(p) for p in prefixes):
                        violations.append({
                            "rule": policy.get("rule", "ARCH-003"), "kind": "platform-signature-leakage",
                            "source_class": cls.fqcn, "target": t,
                            "member": f"{m['name']}:{m['descriptor']}",
                            "reference_kind": member_kind,
                            "message": f"[{policy.get('rule','ARCH-003')}] public {member_kind} {cls.fqcn}.{m['name']} "
                                       f"exposes forbidden type {t} ({policy.get('reason','platform leakage into contract')})",
                        })
        if cls.class_signature:
            for internal in signature_types(cls.class_signature):
                t = dotted(internal)
                if any(t.startswith(p) for p in prefixes) and t != cls.fqcn:
                    violations.append({
                        "rule": policy.get("rule", "ARCH-003"), "kind": "platform-signature-leakage",
                        "source_class": cls.fqcn, "target": t, "member": "<class signature>",
                        "message": f"[{policy.get('rule','ARCH-003')}] class signature of {cls.fqcn} exposes forbidden type {t}",
                    })
        # Inherited interfaces/superclass are covered by reference checks in
        # the internal-boundary and test-isolation modes; also record direct
        # superclass/interface leakage here when it targets a forbidden prefix.
        super_name = dotted(cls.classes.get(cls.super_class, ""))
        if super_name and any(super_name.startswith(p) for p in prefixes):
            violations.append({
                "rule": policy.get("rule", "ARCH-025"), "kind": "platform-superclass-leakage",
                "source_class": cls.fqcn, "target": super_name, "member": "<superclass>",
                "message": f"[ARCH-025] {cls.fqcn} extends forbidden platform/adapter type {super_name}",
            })
    return violations


# ---------------------------------------------------------------------------
# Policy schema validation (fail closed)
# ---------------------------------------------------------------------------

def _is_nonempty_str(value):
    return isinstance(value, str) and bool(value.strip())


def validate_policy(check, policy):
    """Return a list of invalid-policy messages (empty means valid)."""
    errors = []
    if not isinstance(policy, dict):
        return ["policy root must be a JSON object"]
    if check == "deterministic":
        allowed_keys = {"forbidden_refs", "nano_time_allowed_sites", "mutable_globals"}
        for key in policy:
            if key not in allowed_keys:
                errors.append(f"unknown deterministic policy key {key!r}")
        forbidden = policy.get("forbidden_refs")
        if not isinstance(forbidden, list) or not forbidden:
            errors.append("deterministic policy requires a nonempty forbidden_refs list")
        else:
            for i, entry in enumerate(forbidden):
                if not isinstance(entry, dict):
                    errors.append(f"forbidden_refs[{i}] must be an object")
                    continue
                if not _is_nonempty_str(entry.get("owner")):
                    errors.append(f"forbidden_refs[{i}] requires a nonempty owner")
                if entry.get("kind") not in (None, "always", "nanoTime"):
                    errors.append(f"forbidden_refs[{i}] has unknown kind {entry.get('kind')!r}")
        sites = policy.get("nano_time_allowed_sites")
        if not isinstance(sites, list):
            errors.append("deterministic policy requires nano_time_allowed_sites (method-level instrumentation sites)")
        else:
            seen_sites = set()
            for i, site in enumerate(sites):
                if not isinstance(site, dict) or not all(
                        _is_nonempty_str(site.get(k)) for k in ("owner", "method", "descriptor")):
                    errors.append(f"nano_time_allowed_sites[{i}] requires nonempty owner/method/descriptor")
                    continue
                key = (site["owner"], site["method"], site["descriptor"])
                if key in seen_sites:
                    errors.append(f"nano_time_allowed_sites[{i}] duplicates site {key}")
                seen_sites.add(key)
        mutable = policy.get("mutable_globals")
        if not isinstance(mutable, dict):
            errors.append("deterministic policy requires a mutable_globals object")
        else:
            for key in mutable:
                if key not in ("field_allowlist", "reject_static_final_reference_fields"):
                    errors.append(f"unknown mutable_globals key {key!r}")
            allowlist = mutable.get("field_allowlist")
            if not isinstance(allowlist, list):
                errors.append("mutable_globals requires a field_allowlist list")
            else:
                seen_fields = set()
                for i, record in enumerate(allowlist):
                    if not isinstance(record, dict) or not all(
                            _is_nonempty_str(record.get(k))
                            for k in ("owner", "field", "descriptor", "purpose", "ownership")):
                        errors.append(
                            f"mutable_globals.field_allowlist[{i}] requires nonempty "
                            f"owner/field/descriptor/purpose/ownership")
                        continue
                    key = (record["owner"], record["field"], record["descriptor"])
                    if key in seen_fields:
                        errors.append(f"mutable_globals.field_allowlist[{i}] duplicates field {key}")
                    seen_fields.add(key)
    elif check == "internal-boundary":
        for key in policy:
            if key != "protected_rules":
                errors.append(f"unknown internal-boundary policy key {key!r}")
        rules = policy.get("protected_rules")
        if not isinstance(rules, list) or not rules:
            errors.append("internal-boundary policy requires a nonempty protected_rules list")
        elif not all(isinstance(r, dict) for r in rules):
            errors.append("internal-boundary protected_rules entries must be objects")
    elif check == "public-signature":
        for key in policy:
            if key not in ("forbidden_type_prefixes", "rule", "reason"):
                errors.append(f"unknown public-signature policy key {key!r}")
        prefixes = policy.get("forbidden_type_prefixes")
        if not isinstance(prefixes, list) or not prefixes \
                or not all(_is_nonempty_str(p) for p in prefixes):
            errors.append("public-signature policy requires a nonempty forbidden_type_prefixes list")
    return errors


def main(argv=None):
    parser = argparse.ArgumentParser(description="Classfile architecture checks")
    parser.add_argument("--check", required=True,
                        choices=["deterministic", "internal-boundary", "test-isolation", "public-signature"],
                        help="which policy check to run")
    parser.add_argument("--policy", help="JSON policy file (required except for test-isolation, which "
                                         "takes no policy and requires --forbidden-targets instead)")
    parser.add_argument("--forbidden-targets", help="test-isolation: file with one forbidden fqcn per line")
    parser.add_argument("--classes", required=True, help="file with one .class path per line")
    parser.add_argument("--out", help="optional output file for JSON findings")
    parser.add_argument("--require-allowlist-consumed", action="store_true",
                        help="deterministic only: fail if a mutable-global allowlist record "
                             "matched no scanned field (complete-scope scans only)")
    args = parser.parse_args(argv)

    violations = []

    def invalid_input(message):
        violations.append({"rule": "ARCH-CHECK", "kind": "invalid-policy", "message": message})

    policy = None
    if args.check == "test-isolation":
        if args.policy is not None:
            invalid_input("test-isolation takes no --policy; supply --forbidden-targets instead")
        if not args.forbidden_targets:
            invalid_input("test-isolation requires --forbidden-targets")
    else:
        if not args.policy:
            invalid_input(f"{args.check} requires --policy")
        elif not Path(args.policy).is_file():
            invalid_input(f"policy file does not exist: {args.policy}")
        else:
            try:
                policy = json.loads(Path(args.policy).read_text(encoding="utf-8"))
            except Exception as exc:
                invalid_input(f"policy file is not valid JSON ({args.policy}): {exc}")
            else:
                for message in validate_policy(args.check, policy):
                    invalid_input(message)

    forbidden_targets = []
    if args.check == "test-isolation" and args.forbidden_targets:
        if not Path(args.forbidden_targets).is_file():
            invalid_input(f"forbidden-targets file does not exist: {args.forbidden_targets}")
        else:
            seen_targets = set()
            for line in Path(args.forbidden_targets).read_text(encoding="utf-8").splitlines():
                target = line.strip()
                if target and target not in seen_targets:
                    seen_targets.add(target)
                    forbidden_targets.append(target)
            if not forbidden_targets:
                invalid_input("test-isolation forbidden-targets inventory is empty")

    if args.require_allowlist_consumed and args.check != "deterministic":
        invalid_input("--require-allowlist-consumed is only valid with --check deterministic")

    try:
        class_paths = [l.strip() for l in Path(args.classes).read_text(encoding="utf-8").splitlines() if l.strip()]
    except Exception as exc:
        class_paths = []
        invalid_input(f"cannot read classes file {args.classes}: {exc}")

    classes, errors = scan_classes(class_paths)
    violations.extend(errors)
    if not class_paths:
        violations.append({"rule": "ARCH-CHECK", "kind": "empty-scope",
                           "message": f"{args.check} analysis scope is empty"})
    elif not classes and not errors:
        violations.append({"rule": "ARCH-CHECK", "kind": "empty-scope", "message": "no class could be parsed"})

    policy_valid = not any(v.get("kind") == "invalid-policy" for v in violations)
    if policy_valid:
        if args.check == "deterministic":
            violations += check_deterministic(classes, policy,
                                              require_allowlist_consumed=args.require_allowlist_consumed)
        elif args.check == "internal-boundary":
            violations += check_internal_boundaries(classes, policy)
        elif args.check == "public-signature":
            violations += check_public_signatures(classes, policy)
        elif args.check == "test-isolation":
            violations += check_test_isolation(classes, forbidden_targets)

    violations.sort(key=lambda v: json.dumps(v, sort_keys=True))
    if args.out:
        Path(args.out).write_text(json.dumps(violations, indent=2) + "\n", encoding="utf-8")
    for v in violations:
        print(json.dumps(v, sort_keys=True))
    print(f"{args.check}: scanned {len(classes)} classes, {len(violations)} violations")
    return 1 if violations else 0


if __name__ == "__main__":
    sys.exit(main())
