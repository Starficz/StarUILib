"""Verifies JVM bytecode ABI compatibility of dependent mod jar(s) against jars/StarUILib.jar.

    python scripts/check_abi.py <dependent.jar> [<dependent2.jar> ...] [--lib jars/StarUILib.jar]

Parses classfiles directly with Python's stdlib struct module (zero external tools):
checks every constant-pool class, field, method, and interface-method reference into
`org/starficz/starui/` against `jars/StarUILib.jar` (walking superclasses and interfaces).
"""
import argparse
import os
import struct
import sys
import zipfile
from typing import Dict, List, Set, Tuple

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
STARUI_PREFIX = "org/starficz/starui/"


def parse_class(data: bytes) -> dict:
    pos = 0
    magic, minor, major, cp_count = struct.unpack_from(">IHHH", data, pos)
    assert magic == 0xCAFEBABE
    pos += 10

    cp: List = [None] * cp_count
    i = 1
    while i < cp_count:
        tag = data[pos]
        pos += 1
        if tag == 1:  # Utf8
            length, = struct.unpack_from(">H", data, pos)
            pos += 2
            cp[i] = ("Utf8", data[pos:pos + length].decode("utf-8", errors="replace"))
            pos += length
        elif tag in (3, 4):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            idx, = struct.unpack_from(">H", data, pos)
            pos += 2
            cp[i] = (tag, idx)
        elif tag in (9, 10, 11, 12, 17, 18):
            a, b = struct.unpack_from(">HH", data, pos)
            pos += 4
            cp[i] = (tag, a, b)
        elif tag == 15:
            pos += 3
        else:
            raise ValueError(f"Unknown constant-pool tag {tag}")
        i += 1

    def utf8(idx: int) -> str:
        return cp[idx][1]

    def cls_name(idx: int) -> str:
        return utf8(cp[idx][1])

    def nat(idx: int) -> Tuple[str, str]:
        _, ni, di = cp[idx]
        return utf8(ni), utf8(di)

    access, this_idx, super_idx, iface_count = struct.unpack_from(">HHHH", data, pos)
    pos += 8
    this_cls = cls_name(this_idx)
    super_cls = cls_name(super_idx) if super_idx else None
    ifaces = []
    for _ in range(iface_count):
        if_idx, = struct.unpack_from(">H", data, pos)
        pos += 2
        ifaces.append(cls_name(if_idx))

    def read_members() -> Set[Tuple[str, str]]:
        nonlocal pos
        count, = struct.unpack_from(">H", data, pos)
        pos += 2
        out = set()
        for _ in range(count):
            _, name_idx, desc_idx, attr_count = struct.unpack_from(">HHHH", data, pos)
            pos += 8
            out.add((utf8(name_idx), utf8(desc_idx)))
            for _ in range(attr_count):
                _, attr_len = struct.unpack_from(">HI", data, pos)
                pos += 6 + attr_len
        return out

    fields = read_members()
    methods = read_members()

    class_refs: Set[str] = set()
    field_refs: Set[Tuple[str, str, str]] = set()
    method_refs: Set[Tuple[str, str, str]] = set()
    for entry in cp[1:]:
        if not entry:
            continue
        tag = entry[0]
        if tag == 7:
            class_refs.add(utf8(entry[1]))
        elif tag == 9:
            c = cls_name(entry[1])
            n, d = nat(entry[2])
            field_refs.add((c, n, d))
        elif tag in (10, 11):
            c = cls_name(entry[1])
            n, d = nat(entry[2])
            method_refs.add((c, n, d))

    return {
        "major": major,
        "this": this_cls,
        "super": super_cls,
        "ifaces": ifaces,
        "fields": fields,
        "methods": methods,
        "class_refs": class_refs,
        "field_refs": field_refs,
        "method_refs": method_refs,
    }


def load_jar(jar_path: str) -> Dict[str, dict]:
    classes: Dict[str, dict] = {}
    with zipfile.ZipFile(jar_path) as z:
        for name in z.namelist():
            if name.endswith(".class"):
                info = parse_class(z.read(name))
                classes[info["this"]] = info
    return classes


def has_member(lib: Dict[str, dict], cls: str, name: str, desc: str, kind: str) -> bool:
    seen: Set[str] = set()
    stack = [cls]
    while stack:
        cur = stack.pop()
        if cur in seen:
            continue
        seen.add(cur)
        info = lib.get(cur)
        if not info:
            # External superclass/interface (JDK / Starsector API / Kotlin runtime): assume resolved outside StarUILib.
            if not cur.startswith(STARUI_PREFIX):
                return True
            continue
        if (name, desc) in info[kind]:
            return True
        if info["super"]:
            stack.append(info["super"])
        stack.extend(info["ifaces"])
    return False


def main() -> None:
    p = argparse.ArgumentParser(description="Check bytecode ABI compatibility against StarUILib.jar.")
    p.add_argument("dependents", nargs="+", help="Dependent mod jar(s) to verify.")
    p.add_argument("--lib", default=os.path.join(ROOT, "jars", "StarUILib.jar"), help="Path to StarUILib.jar.")
    args = p.parse_args()

    lib = load_jar(args.lib)
    failed = False
    for dep_jar in args.dependents:
        dep_classes = load_jar(dep_jar)
        c_refs: Set[str] = set()
        f_refs: Set[Tuple[str, str, str]] = set()
        m_refs: Set[Tuple[str, str, str]] = set()
        for info in dep_classes.values():
            for c in info["class_refs"]:
                if c.startswith(STARUI_PREFIX):
                    c_refs.add(c)
            for ref in info["field_refs"]:
                if ref[0].startswith(STARUI_PREFIX):
                    f_refs.add(ref)
            for ref in info["method_refs"]:
                if ref[0].startswith(STARUI_PREFIX):
                    m_refs.add(ref)

        missing_c = sorted(c for c in c_refs if c not in lib)
        missing_f = sorted(r for r in f_refs if not has_member(lib, r[0], r[1], r[2], "fields"))
        missing_m = sorted(r for r in m_refs if not has_member(lib, r[0], r[1], r[2], "methods"))
        total = len(c_refs) + len(f_refs) + len(m_refs)
        missing = len(missing_c) + len(missing_f) + len(missing_m)
        status = "PASS" if missing == 0 else "FAIL"
        print(
            f"ABI {status}: {os.path.basename(dep_jar)} -> {total - missing}/{total} StarUI refs "
            f"(classes={len(c_refs)}, fields={len(f_refs)}, methods={len(m_refs)})"
        )
        for c in missing_c:
            print(f"  MISSING CLASS:  {c}", file=sys.stderr)
        for c, n, d in missing_f:
            print(f"  MISSING FIELD:  {c}.{n}:{d}", file=sys.stderr)
        for c, n, d in missing_m:
            print(f"  MISSING METHOD: {c}.{n}{d}", file=sys.stderr)
        if missing > 0:
            failed = True

    if failed:
        sys.exit(1)


if __name__ == "__main__":
    main()
