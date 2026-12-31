"""Generates a compact public API signature cheatsheet for StarUILib.

    python scripts/gen_api_signatures.py [--check]

Walks the public Kotlin sources under src/org/starficz/starui/ (excluding patches/, internal/, layout/, and
internal-only runtime/ and vanilla/ files), parses public Kotlin declarations with a pure-Python stdlib lexer and
structural parser, strips bodies and hidden/internal/private members, and writes API.md at the repository root
(shipped in the release zip; synced into local starsector-ui by scripts/sync_starsector_ui.py).

With --check, exits non-zero if API.md is missing or out of date.
"""
import argparse
import json
import os
import re
import sys
from dataclasses import dataclass, field
from typing import Dict, List, Optional, Set, Tuple

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "src", "org", "starficz", "starui")
OUT_ROOT_MD = os.path.join(ROOT, "API.md")

SKIP_DIRS = {"patches", "internal", "layout"}
PACKAGE_ORDER = [
    "org.starficz.starui",
    "org.starficz.starui.components",
    "org.starficz.starui.window",
    "org.starficz.starui.modifier",
    "org.starficz.starui.vanilla",
    "org.starficz.starui.runtime",
]

MODIFIER_WORDS = {
    "public", "private", "internal", "protected",
    "open", "final", "abstract", "sealed", "data", "enum", "annotation", "value", "inner",
    "inline", "noinline", "crossinline", "infix", "operator", "override", "const",
    "lateinit", "vararg", "tailrec", "suspend", "actual", "expect", "external",
}
DECL_KEYWORDS = {"class", "interface", "object", "fun", "val", "var", "typealias", "constructor"}
SKIP_ANY_OVERRIDES = {"toString", "equals", "hashCode"}
SKIP_BASE_PLUGIN_OVERRIDES = {"positionChanged", "buttonPressed", "renderBelow", "render", "advance", "processInput"}

MAX_LINE = 160


@dataclass
class Tok:
    kind: str   # ID, NUM, STR, KDOC, SYM, NL
    text: str
    line: int


def tokenize(src: str) -> List[Tok]:
    """Tokenizes Kotlin source, preserving KDoc comments and newlines while skipping other comments."""
    src = src.replace("\r\n", "\n").replace("\r", "\n")
    tokens: List[Tok] = []
    i = 0
    n = len(src)
    line = 1

    while i < n:
        ch = src[i]
        if ch == "\n":
            tokens.append(Tok("NL", "\n", line))
            line += 1
            i += 1
            continue
        if ch in " \t":
            i += 1
            continue
        if ch == "/" and i + 1 < n and src[i + 1] == "/":
            i += 2
            while i < n and src[i] != "\n":
                i += 1
            continue
        if ch == "/" and i + 1 < n and src[i + 1] == "*":
            start = i
            start_line = line
            is_kdoc = (i + 2 < n and src[i + 2] == "*" and not (i + 3 < n and src[i + 3] == "/"))
            i += 2
            depth = 1
            while i < n and depth > 0:
                if src[i] == "\n":
                    line += 1
                    i += 1
                elif src[i] == "/" and i + 1 < n and src[i + 1] == "*":
                    depth += 1
                    i += 2
                elif src[i] == "*" and i + 1 < n and src[i + 1] == "/":
                    depth -= 1
                    i += 2
                else:
                    i += 1
            if is_kdoc:
                tokens.append(Tok("KDOC", src[start:i], start_line))
            continue
        if ch == '"' and i + 2 < n and src[i:i + 3] == '"""':
            start = i
            start_line = line
            i += 3
            while i < n:
                if src[i:i + 3] == '"""':
                    i += 3
                    break
                if src[i] == "\n":
                    line += 1
                i += 1
            tokens.append(Tok("STR", src[start:i], start_line))
            continue
        if ch == '"':
            start = i
            start_line = line
            i += 1
            while i < n:
                if src[i] == "\\" and i + 1 < n:
                    if src[i + 1] == "\n":
                        line += 1
                    i += 2
                elif src[i] == '"':
                    i += 1
                    break
                else:
                    if src[i] == "\n":
                        line += 1
                    i += 1
            tokens.append(Tok("STR", src[start:i], start_line))
            continue
        if ch == "'":
            start = i
            start_line = line
            i += 1
            while i < n:
                if src[i] == "\\" and i + 1 < n:
                    i += 2
                elif src[i] == "'":
                    i += 1
                    break
                else:
                    i += 1
            tokens.append(Tok("STR", src[start:i], start_line))
            continue
        if ch == "`":
            start = i
            start_line = line
            i += 1
            while i < n and src[i] != "`":
                i += 1
            if i < n:
                i += 1
            tokens.append(Tok("ID", src[start:i], start_line))
            continue
        if ch.isalpha() or ch == "_":
            start = i
            while i < n and (src[i].isalnum() or src[i] == "_"):
                i += 1
            tokens.append(Tok("ID", src[start:i], line))
            continue
        if ch.isdigit():
            start = i
            while i < n and (src[i].isalnum() or src[i] == "_"):
                i += 1
            if i + 1 < n and src[i] == "." and src[i + 1].isdigit():
                i += 1
                while i < n and (src[i].isalnum() or src[i] == "_"):
                    i += 1
            tokens.append(Tok("NUM", src[start:i], line))
            continue
        if i + 1 < n and src[i:i + 2] in ("->", "..", "::", "?:", "?.", "==", "!=", "<=", ">=", "&&", "||", "+=", "-=", "*=", "/="):
            tokens.append(Tok("SYM", src[i:i + 2], line))
            i += 2
            continue
        tokens.append(Tok("SYM", ch, line))
        i += 1
    return tokens


def join_tokens(toks: List[Tok]) -> str:
    """Renders a slice of tokens back into clean single-line Kotlin syntax."""
    out: List[str] = []
    no_space_before = {",", ")", "]", ">", ":", ".", "?.", "::", "?", ";", ".."}
    no_space_after = {"(", "[", "<", ".", "?.", "::", "@", ".."}
    space_both = {"->", "=", "?:", "+=", "-=", "*=", "/=", "==", "!=", "<=", ">=", "&&", "||"}
    prev: Optional[Tok] = None
    for t in toks:
        if t.kind in ("NL", "KDOC"):
            continue
        txt = t.text
        if prev is not None:
            pt = prev.text
            need_space = True
            if txt in no_space_before or pt in no_space_after:
                need_space = False
            elif txt == "(" and (prev.kind == "ID" or pt in (")", ">", "]")) and pt not in ("if", "when", "while", "for"):
                need_space = False
            elif txt == "<" and prev.kind == "ID" and pt not in ("fun", "val", "var", "operator", "infix", "inline"):
                need_space = False
            elif pt == "-" and prev.kind == "SYM" and t.kind == "NUM":
                need_space = False
            elif pt == "?" and txt in (".", ",", ")", ">", "]", "="):
                need_space = False
            elif pt == ":" and txt != ":":
                need_space = True
            if pt in (",", ";"):
                need_space = True
            if txt in space_both or pt in space_both or pt in ("in", "is", "as"):
                need_space = True
            if need_space:
                out.append(" ")
        out.append(txt)
        prev = t
    s = "".join(out)
    s = re.sub(r"\s+,", ",", s)
    s = re.sub(r"\(\s+", "(", s)
    s = re.sub(r"\s+\)", ")", s)
    s = re.sub(r"\{\s+\}", "{}", s)
    s = re.sub(r"\s+\?(?!:)", "?", s)
    s = re.sub(r"\s+\.", ".", s)
    s = re.sub(r"\.\s+", ".", s)
    s = re.sub(r"([=(,\[])\s*-\s+(\d)", r"\1 -\2", s)
    return s.strip()


def clean_kdoc(raw: Optional[str], max_len: int = 56) -> Optional[str]:
    """Extracts a concise, single-line summary sentence from KDoc (zero em dashes)."""
    if not raw:
        return None
    body = raw.strip()
    if body.startswith("/**"):
        body = body[3:]
    if body.endswith("*/"):
        body = body[:-2]
    lines = []
    in_code = False
    for line in body.splitlines():
        s = line.strip()
        if s.startswith("*"):
            s = s[1:].strip()
        if s.startswith("```"):
            in_code = not in_code
            continue
        if in_code:
            continue
        if s.startswith("@"):
            break
        if not s:
            if lines:
                break
            continue
        lines.append(s)
    if not lines:
        return None
    text = " ".join(lines)
    text = re.sub(r"\[([^\]]+)\]\[[^\]]+\]", r"`\1`", text)
    text = re.sub(r"\[([^\]]+)\]", r"`\1`", text)
    text = text.replace("**", "").replace("\u2014", " - ").replace("\u2013", "-")
    text = re.sub(r"\s+", " ", text).strip()
    m = re.search(r"(?<!e\.g)(?<!i\.e)(?<!\d)\.(?:\s|$)", text)
    if m:
        text = text[:m.start() + 1].strip()
    if len(text) > max_len:
        # Cut at top-level `: ` or `; ` (never inside parentheses)
        depth = 0
        cut_at = -1
        for idx, ch in enumerate(text):
            if ch == "(":
                depth += 1
            elif ch == ")":
                depth = max(0, depth - 1)
            elif depth == 0 and idx >= 18 and idx <= max_len and text[idx:idx + 2] in (": ", "; "):
                cut_at = idx
                break
        if cut_at > 0:
            text = text[:cut_at].strip()
    if len(text) > max_len:
        cut = text[:max_len - 3].rsplit(" ", 1)[0].rstrip(",;:")
        # Drop unclosed parenthetical fragment if truncation landed inside (...)
        if cut.count("(") > cut.count(")"):
            cut = cut[:cut.rfind("(")].rstrip(",;: ")
        text = cut + "..."
    return text if text else None


def skip_ws_nl(tokens: List[Tok], i: int, end: int) -> int:
    while i < end and tokens[i].kind == "NL":
        i += 1
    return i


def match_balanced(tokens: List[Tok], i: int, end: int, open_ch: str, close_ch: str) -> int:
    depth = 0
    while i < end:
        t = tokens[i]
        if t.kind == "SYM":
            if t.text == open_ch:
                depth += 1
            elif t.text == close_ch:
                depth -= 1
                if depth == 0:
                    return i + 1
        i += 1
    return end


def split_top_level(tokens: List[Tok], sep: str = ",") -> List[List[Tok]]:
    parts: List[List[Tok]] = []
    cur: List[Tok] = []
    p = b = c = a = 0
    for t in tokens:
        if t.kind == "SYM":
            if t.text == "(":
                p += 1
            elif t.text == ")":
                p = max(0, p - 1)
            elif t.text == "[":
                b += 1
            elif t.text == "]":
                b = max(0, b - 1)
            elif t.text == "{":
                c += 1
            elif t.text == "}":
                c = max(0, c - 1)
            elif t.text == "<":
                a += 1
            elif t.text == ">":
                a = max(0, a - 1)
            elif t.text == sep and p == 0 and b == 0 and c == 0 and a == 0:
                if any(x.kind not in ("NL", "KDOC") for x in cur):
                    parts.append(cur)
                cur = []
                continue
        cur.append(t)
    if any(x.kind not in ("NL", "KDOC") for x in cur):
        parts.append(cur)
    return parts


def infer_type_from_expr(
    expr_toks: List[Tok],
    fallback_receiver: Optional[str] = None,
    known_funs: Optional[Dict[str, str]] = None,
    known_types: Optional[Set[str]] = None,
    is_fun: bool = False,
) -> Optional[str]:
    """Best-effort inference for untyped public val/var/fun single-expression definitions."""
    clean = [t for t in expr_toks if t.kind not in ("NL", "KDOC")]
    if not clean:
        return None
    s = join_tokens(clean)
    if s in ("true", "false"):
        return "Boolean"
    if re.fullmatch(r"-?\d+(\.\d+)?[fF]", s):
        return "Float"
    if re.fullmatch(r"-?\d+[lL]", s):
        return "Long"
    if re.fullmatch(r"-?\d+", s):
        return "Int"
    if len(clean) == 1 and clean[0].kind == "STR":
        return "String"
    # Trailing cast: `... as Boolean`, `... as Color`, `... as ShipVariantAPI?`
    m_as = re.search(r"\bas\s+([A-Z][A-Za-z0-9_<>, ?.*]*)$", s)
    if m_as:
        return m_as.group(1).strip()
    # Known same-file function call (e.g. `Divider = Spacer(...)` -> CustomPanelAPI) or declared type ctor
    m_call = re.match(r"^([A-Za-z_][A-Za-z0-9_]*)\s*\(", s)
    if m_call:
        callee = m_call.group(1)
        if known_funs and callee in known_funs:
            return known_funs[callee]
        if known_types and callee in known_types:
            return callee
        if callee[0].isupper() and not is_fun:
            return callee
    if s in ("x", "y", "x + width", "y + height", "position.centerX", "position.centerY", "left + right", "top + bottom"):
        return "Float"
    if fallback_receiver == "Modifier":
        return "Modifier"
    if s.startswith("PaddingValues."):
        return "PaddingValues"
    if s.startswith("Size."):
        return "Size"
    if s.startswith("Axis."):
        return "Axis"
    return None


def is_hidden_deprecated(annotations: List[str]) -> bool:
    for ann in annotations:
        if ann.startswith("@Deprecated") and "HIDDEN" in ann:
            return True
    return False


def format_annotations(annotations: List[str]) -> List[str]:
    return [a for a in annotations if a.startswith("@DslMarker") or a.startswith("@Deprecated")]


def skip_expression(tokens: List[Tok], i: int, end: int) -> int:
    p = b = c = 0
    while i < end:
        t = tokens[i]
        if t.kind == "SYM":
            if t.text == "(":
                p += 1
            elif t.text == ")":
                if p == 0:
                    break
                p -= 1
            elif t.text == "[":
                b += 1
            elif t.text == "]":
                if b == 0:
                    break
                b -= 1
            elif t.text == "{":
                c += 1
            elif t.text == "}":
                if c == 0:
                    break
                c -= 1
            elif t.text == ";" and p == 0 and b == 0 and c == 0:
                return i + 1
        elif t.kind == "NL" and p == 0 and b == 0 and c == 0:
            j = skip_ws_nl(tokens, i + 1, end)
            if j >= end:
                return j
            nxt = tokens[j]
            if nxt.kind == "SYM" and nxt.text in (".", "?.", "?:", "+", "-", "*", "/", "&&", "||", "==", "!=", "<=", ">=", "->", "{"):
                i = j
                continue
            if nxt.kind == "ID" and nxt.text in ("else", "then", "or", "and", "to", "as", "is"):
                i = j
                continue
            k = i - 1
            while k >= 0 and tokens[k].kind in ("NL", "KDOC"):
                k -= 1
            if k >= 0:
                prev = tokens[k]
                if prev.kind == "SYM" and prev.text in ("=", "+", "-", "*", "/", "&&", "||", "?:", ".", "?.", "->", ","):
                    i = j
                    continue
                if prev.kind == "ID" and prev.text in ("else", "return", "throw", "then"):
                    i = j
                    continue
            return j
        i += 1
    return i


def parse_type_tokens(tokens: List[Tok], i: int, end: int, stop_syms: set, stop_ids: set) -> Tuple[List[Tok], int]:
    out: List[Tok] = []
    p = b = a = 0
    while i < end:
        t = tokens[i]
        if t.kind == "NL" and p == 0 and b == 0 and a == 0:
            j = skip_ws_nl(tokens, i + 1, end)
            if j < end and tokens[j].kind == "SYM" and tokens[j].text in ("->", ".", "?"):
                i = j
                continue
            break
        if t.kind == "KDOC":
            i += 1
            continue
        if p == 0 and b == 0 and a == 0:
            if t.kind == "SYM" and t.text in stop_syms:
                break
            if t.kind == "ID" and t.text in stop_ids:
                break
        if t.kind == "SYM":
            if t.text == "(":
                p += 1
            elif t.text == ")":
                if p == 0:
                    break
                p -= 1
            elif t.text == "[":
                b += 1
            elif t.text == "]":
                if b == 0:
                    break
                b -= 1
            elif t.text == "<":
                a += 1
            elif t.text == ">":
                if a == 0:
                    break
                a -= 1
        out.append(t)
        i += 1
    return out, i


@dataclass
class Decl:
    kind: str  # typealias, class, interface, object, companion, enum, fun, val, var, constructor
    name: str
    header: str
    params: List[str] = field(default_factory=list)
    return_type: Optional[str] = None
    supertypes: Optional[str] = None
    enum_entries: List[str] = field(default_factory=list)
    children: List["Decl"] = field(default_factory=list)
    kdoc: Optional[str] = None
    annotations: List[str] = field(default_factory=list)
    inline_init: Optional[str] = None


def parse_primary_ctor_params(param_toks: List[Tok], ctor_public: bool) -> Tuple[List[str], List[Decl]]:
    raw_params = split_top_level(param_toks, ",")
    ctor_params: List[str] = []
    lifted_props: List[Decl] = []

    for chunk in raw_params:
        kdoc = None
        i = 0
        m = len(chunk)
        mods: List[str] = []
        while i < m:
            t = chunk[i]
            if t.kind == "NL":
                i += 1
                continue
            if t.kind == "KDOC":
                kdoc = clean_kdoc(t.text)
                i += 1
                continue
            if t.kind == "SYM" and t.text == "@":
                i += 1
                if i < m and chunk[i].kind == "ID":
                    i += 1
                if i < m and chunk[i].kind == "SYM" and chunk[i].text == "(":
                    i = match_balanced(chunk, i, m, "(", ")")
                continue
            if t.kind == "ID" and t.text in MODIFIER_WORDS:
                mods.append(t.text)
                i += 1
                continue
            break

        vis = next((x for x in mods if x in ("private", "internal", "protected")), None)
        rest = [t for t in chunk[i:] if t.kind not in ("NL", "KDOC")]
        if not rest:
            continue

        if ctor_public:
            if vis in ("private", "internal") and rest[0].text in ("val", "var"):
                formatted = join_tokens(rest[1:])
            else:
                kept_mods = [x for x in mods if x in ("vararg", "override")]
                prefix = (" ".join(kept_mods) + " ") if kept_mods else ""
                formatted = prefix + join_tokens(rest)
            ctor_params.append(formatted)
        else:
            if vis is None and rest[0].kind == "ID" and rest[0].text in ("val", "var"):
                prop_kw = rest[0].text
                eq_idx = next((idx for idx, tok in enumerate(rest) if tok.kind == "SYM" and tok.text == "="), len(rest))
                sig = join_tokens(rest[1:eq_idx])
                pname = rest[1].text if len(rest) > 1 else ""
                lifted_props.append(Decl(kind=prop_kw, name=pname, header=f"{prop_kw} {sig}", kdoc=kdoc))

    return ctor_params, lifted_props


def parse_fun_params(param_toks: List[Tok]) -> List[str]:
    parts = split_top_level(param_toks, ",")
    params: List[str] = []
    for chunk in parts:
        cleaned = [t for t in chunk if t.kind not in ("NL", "KDOC")]
        if cleaned:
            params.append(join_tokens(cleaned))
    return params


def parse_enum_entries(tokens: List[Tok], i: int, end: int) -> Tuple[List[str], int]:
    entries: List[str] = []
    while i < end:
        i = skip_ws_nl(tokens, i, end)
        if i >= end:
            break
        t = tokens[i]
        if t.kind == "KDOC":
            i += 1
            continue
        if t.kind == "SYM" and t.text == ";":
            return entries, i + 1
        if t.kind == "SYM" and t.text == "}":
            return entries, i
        if t.kind == "SYM" and t.text == "@":
            i += 1
            if i < end and tokens[i].kind == "ID":
                i += 1
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "(":
                i = match_balanced(tokens, i, end, "(", ")")
            continue
        if t.kind == "ID":
            entries.append(t.text)
            i += 1
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "(":
                i = match_balanced(tokens, i, end, "(", ")")
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "{":
                i = match_balanced(tokens, i, end, "{", "}")
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == ",":
                i += 1
                continue
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == ";":
                return entries, i + 1
            continue
        i += 1
    return entries, i


def parse_declarations(
    tokens: List[Tok],
    start: int,
    end: int,
    in_class: bool = False,
    known_funs: Optional[Dict[str, str]] = None,
    known_types: Optional[Set[str]] = None,
    internal_members_by_class: Optional[Dict[str, Set[str]]] = None,
    enclosing_supertypes: Optional[List[str]] = None,
    enclosing_class_name: Optional[str] = None,
) -> List[Decl]:
    if known_funs is None:
        known_funs = {}
    if known_types is None:
        known_types = set()
    if internal_members_by_class is None:
        internal_members_by_class = {}

    decls: List[Decl] = []
    i = start
    pending_kdoc: Optional[str] = None

    while i < end:
        t = tokens[i]
        if t.kind == "NL":
            i += 1
            continue
        if t.kind == "KDOC":
            pending_kdoc = clean_kdoc(t.text)
            i += 1
            continue
        if t.kind == "SYM" and t.text == ";":
            i += 1
            continue
        if t.kind == "ID" and t.text in ("package", "import"):
            pending_kdoc = None
            while i < end and tokens[i].kind != "NL":
                i += 1
            continue
        if t.kind == "ID" and t.text == "init":
            pending_kdoc = None
            i = skip_ws_nl(tokens, i + 1, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "{":
                i = match_balanced(tokens, i, end, "{", "}")
            continue

        annotations: List[str] = []
        modifiers: List[str] = []
        is_companion = False

        while i < end:
            cur = tokens[i]
            if cur.kind == "NL":
                i += 1
                continue
            if cur.kind == "KDOC":
                pending_kdoc = clean_kdoc(cur.text)
                i += 1
                continue
            if cur.kind == "SYM" and cur.text == "@":
                ann_start = i
                i += 1
                while i < end and (tokens[i].kind == "ID" or (tokens[i].kind == "SYM" and tokens[i].text in (":", "."))):
                    i += 1
                if i < end and tokens[i].kind == "SYM" and tokens[i].text == "(":
                    i = match_balanced(tokens, i, end, "(", ")")
                annotations.append(join_tokens(tokens[ann_start:i]))
                continue
            if cur.kind == "ID" and cur.text == "companion":
                is_companion = True
                i += 1
                continue
            if cur.kind == "ID" and cur.text in MODIFIER_WORDS:
                modifiers.append(cur.text)
                i += 1
                continue
            break

        if i >= end:
            break

        kw_tok = tokens[i]
        kdoc = pending_kdoc
        pending_kdoc = None

        if kw_tok.kind != "ID" or kw_tok.text not in DECL_KEYWORDS:
            if kw_tok.kind == "SYM" and kw_tok.text == "{":
                i = match_balanced(tokens, i, end, "{", "}")
            else:
                i += 1
            continue

        kw = kw_tok.text
        vis = next((m for m in modifiers if m in ("private", "internal", "protected")), None)
        is_public = (vis is None) and not is_hidden_deprecated(annotations)
        kept_anns = format_annotations(annotations)
        i += 1

        if kw == "typealias":
            i = skip_ws_nl(tokens, i, end)
            name_start = i
            while i < end and not (tokens[i].kind == "SYM" and tokens[i].text == "="):
                i += 1
            lhs = join_tokens(tokens[name_start:i])
            if i < end and tokens[i].text == "=":
                i += 1
            rhs_start = i
            i = skip_expression(tokens, i, end)
            rhs = join_tokens(tokens[rhs_start:i])
            if is_public:
                decls.append(Decl(kind="typealias", name=lhs, header=f"typealias {lhs} = {rhs}", kdoc=kdoc, annotations=kept_anns))
            continue

        if kw == "constructor":
            i = skip_ws_nl(tokens, i, end)
            params: List[str] = []
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "(":
                p_end = match_balanced(tokens, i, end, "(", ")")
                params = parse_fun_params(tokens[i + 1:p_end - 1])
                i = p_end
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == ":":
                i += 1
                i = skip_ws_nl(tokens, i, end)
                if i < end and tokens[i].kind == "ID" and tokens[i].text in ("this", "super"):
                    i += 1
                    i = skip_ws_nl(tokens, i, end)
                    if i < end and tokens[i].kind == "SYM" and tokens[i].text == "(":
                        i = match_balanced(tokens, i, end, "(", ")")
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "{":
                i = match_balanced(tokens, i, end, "{", "}")
            if is_public:
                decls.append(Decl(kind="constructor", name="constructor", header="constructor", params=params, kdoc=kdoc, annotations=kept_anns))
            continue

        if kw in ("class", "interface", "object"):
            i = skip_ws_nl(tokens, i, end)
            name = ""
            if i < end and tokens[i].kind == "ID":
                name = tokens[i].text
                i += 1
            type_params = ""
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "<":
                tp_end = match_balanced(tokens, i, end, "<", ">")
                type_params = join_tokens(tokens[i:tp_end])
                i = tp_end
            ctor_vis: Optional[str] = None
            ctor_params: List[str] = []
            lifted_props: List[Decl] = []
            i = skip_ws_nl(tokens, i, end)
            saved = i
            p_mods: List[str] = []
            while i < end and tokens[i].kind == "ID" and tokens[i].text in MODIFIER_WORDS:
                p_mods.append(tokens[i].text)
                i += 1
                i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "ID" and tokens[i].text == "constructor":
                ctor_vis = next((m for m in p_mods if m in ("private", "internal", "protected")), None)
                i += 1
                i = skip_ws_nl(tokens, i, end)
            else:
                i = saved
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "(":
                p_end = match_balanced(tokens, i, end, "(", ")")
                is_enum = "enum" in modifiers
                ctor_public = (ctor_vis is None) and not is_enum
                ctor_params, lifted_props = parse_primary_ctor_params(tokens[i + 1:p_end - 1], ctor_public)
                i = p_end
            supertypes: Optional[str] = None
            clean_sts: List[str] = []
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == ":":
                i += 1
                st_toks: List[Tok] = []
                p = b = a = 0
                while i < end:
                    ct = tokens[i]
                    if p == 0 and b == 0 and a == 0:
                        if ct.kind == "SYM" and ct.text == "{":
                            break
                        if ct.kind == "NL":
                            j = skip_ws_nl(tokens, i + 1, end)
                            if j < end and tokens[j].kind == "SYM" and tokens[j].text == "{":
                                i = j
                                break
                            prev_non_nl = st_toks[-1] if st_toks else None
                            if prev_non_nl is not None and prev_non_nl.kind == "SYM" and prev_non_nl.text == ",":
                                i = j
                                continue
                            if prev_non_nl is None:
                                i = j
                                continue
                            i = j
                            break
                    if ct.kind == "SYM":
                        if ct.text == "(":
                            p += 1
                        elif ct.text == ")":
                            p = max(0, p - 1)
                        elif ct.text == "[":
                            b += 1
                        elif ct.text == "]":
                            b = max(0, b - 1)
                        elif ct.text == "<":
                            a += 1
                        elif ct.text == ">":
                            a = max(0, a - 1)
                    if ct.kind not in ("NL", "KDOC"):
                        st_toks.append(ct)
                    i += 1
                for sp in split_top_level(st_toks, ","):
                    out_sp: List[Tok] = []
                    idx = 0
                    while idx < len(sp):
                        if sp[idx].kind == "ID" and sp[idx].text == "by":
                            break
                        if sp[idx].kind == "SYM" and sp[idx].text == "(":
                            idx = match_balanced(sp, idx, len(sp), "(", ")")
                            continue
                        out_sp.append(sp[idx])
                        idx += 1
                    txt = join_tokens(out_sp)
                    if txt and txt not in ("VanillaStoreEntry",):
                        clean_sts.append(txt)
                if clean_sts:
                    supertypes = ", ".join(clean_sts)

            enum_entries: List[str] = []
            children: List[Decl] = []
            if name and not is_companion:
                known_types.add(name)
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "{":
                b_end = match_balanced(tokens, i, end, "{", "}")
                if is_public:
                    inner_start = i + 1
                    if "enum" in modifiers:
                        enum_entries, inner_start = parse_enum_entries(tokens, inner_start, b_end - 1)
                    children = parse_declarations(
                        tokens, inner_start, b_end - 1,
                        in_class=True,
                        known_funs=known_funs,
                        known_types=known_types,
                        internal_members_by_class=internal_members_by_class,
                        enclosing_supertypes=clean_sts,
                        enclosing_class_name=name or enclosing_class_name,
                    )
                i = b_end

            if is_public:
                kept_mods = [m for m in modifiers if m in ("sealed", "data", "enum", "annotation", "abstract", "open", "value")]
                if is_companion:
                    hdr = "companion object" + (f" {name}" if name else "")
                    kind = "companion"
                else:
                    prefix = (" ".join(kept_mods) + " ") if kept_mods else ""
                    hdr = f"{prefix}{kw} {name}{type_params}"
                    kind = "enum" if "enum" in modifiers else kw
                all_children = lifted_props + children
                if kind == "companion" and not all_children and not supertypes:
                    continue
                decls.append(Decl(
                    kind=kind,
                    name=name or "companion",
                    header=hdr,
                    params=ctor_params,
                    supertypes=supertypes,
                    enum_entries=enum_entries,
                    children=all_children,
                    kdoc=kdoc,
                    annotations=kept_anns,
                ))
            continue

        if kw == "fun":
            i = skip_ws_nl(tokens, i, end)
            type_params = ""
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "<":
                tp_end = match_balanced(tokens, i, end, "<", ">")
                type_params = join_tokens(tokens[i:tp_end]) + " "
                i = tp_end
            i = skip_ws_nl(tokens, i, end)
            sig_start = i
            a_depth = 0
            while i < end:
                ct = tokens[i]
                if ct.kind == "SYM":
                    if ct.text == "<":
                        a_depth += 1
                    elif ct.text == ">":
                        a_depth = max(0, a_depth - 1)
                    elif ct.text == "(" and a_depth == 0:
                        break
                i += 1
            fn_name_part = join_tokens(tokens[sig_start:i])
            receiver = fn_name_part.rsplit(".", 1)[0] if "." in fn_name_part else None
            simple_name = fn_name_part.rsplit(".", 1)[-1]
            params: List[str] = []
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "(":
                p_end = match_balanced(tokens, i, end, "(", ")")
                params = parse_fun_params(tokens[i + 1:p_end - 1])
                i = p_end
            ret_type: Optional[str] = None
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == ":":
                i += 1
                rt_toks, i = parse_type_tokens(tokens, i, end, {"=", "{", ";"}, {"where"})
                ret_type = join_tokens(rt_toks)
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "ID" and tokens[i].text == "where":
                while i < end and not (tokens[i].kind == "SYM" and tokens[i].text in ("=", "{")):
                    i += 1
            expr_toks: List[Tok] = []
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "{":
                i = match_balanced(tokens, i, end, "{", "}")
            elif i < end and tokens[i].kind == "SYM" and tokens[i].text == "=":
                i += 1
                e_start = i
                i = skip_expression(tokens, i, end)
                expr_toks = tokens[e_start:i]

            if vis == "internal" and enclosing_class_name:
                internal_members_by_class.setdefault(enclosing_class_name, set()).add(simple_name)

            if is_public:
                if "override" in modifiers:
                    if simple_name in SKIP_ANY_OVERRIDES:
                        continue
                    # Override of an internal superclass member inherits internal visibility
                    if enclosing_supertypes and any(
                        simple_name in internal_members_by_class.get(st, ()) for st in enclosing_supertypes
                    ):
                        continue
                    if enclosing_supertypes and "BaseCustomUIPanelPlugin" in enclosing_supertypes and simple_name in SKIP_BASE_PLUGIN_OVERRIDES:
                        continue
                if ret_type is None and expr_toks:
                    ret_type = infer_type_from_expr(expr_toks, fallback_receiver=receiver, known_funs=known_funs, known_types=known_types, is_fun=True)
                if ret_type and not in_class:
                    known_funs[simple_name] = ret_type
                kept_mods = [m for m in modifiers if m in ("infix", "operator", "inline", "suspend")]
                prefix = (" ".join(kept_mods) + " ") if kept_mods else ""
                hdr = f"{prefix}fun {type_params}{fn_name_part}"
                decls.append(Decl(kind="fun", name=simple_name, header=hdr, params=params, return_type=ret_type, kdoc=kdoc, annotations=kept_anns))
            continue

        if kw in ("val", "var"):
            i = skip_ws_nl(tokens, i, end)
            type_params = ""
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "<":
                tp_end = match_balanced(tokens, i, end, "<", ">")
                type_params = join_tokens(tokens[i:tp_end]) + " "
                i = tp_end
            name_start = i
            a_depth = 0
            while i < end:
                ct = tokens[i]
                if ct.kind == "NL" and a_depth == 0:
                    break
                if ct.kind == "SYM":
                    if ct.text == "<":
                        a_depth += 1
                    elif ct.text == ">":
                        a_depth = max(0, a_depth - 1)
                    elif a_depth == 0 and ct.text in (":", "=", ";"):
                        break
                if ct.kind == "ID" and a_depth == 0:
                    if ct.text == "by":
                        break
                    if ct.text == "get":
                        j = skip_ws_nl(tokens, i + 1, end)
                        if j < end and tokens[j].kind == "SYM" and tokens[j].text == "(":
                            break
                i += 1
            prop_name = join_tokens(tokens[name_start:i])
            receiver = prop_name.rsplit(".", 1)[0] if "." in prop_name else None
            simple_name = prop_name.rsplit(".", 1)[-1]
            prop_type: Optional[str] = None
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == ":":
                i += 1
                pt_toks, i = parse_type_tokens(tokens, i, end, {"=", ";"}, {"by", "get", "set"})
                prop_type = join_tokens(pt_toks)
            init_toks: List[Tok] = []
            i = skip_ws_nl(tokens, i, end)
            if i < end and tokens[i].kind == "SYM" and tokens[i].text == "=":
                i += 1
                e_start = i
                i = skip_expression(tokens, i, end)
                init_toks = tokens[e_start:i]
            elif i < end and tokens[i].kind == "ID" and tokens[i].text == "by":
                i += 1
                i = skip_expression(tokens, i, end)

            setter_restricted = False
            getter_expr: List[Tok] = []
            for _ in range(2):
                saved = i
                i = skip_ws_nl(tokens, i, end)
                acc_mods: List[str] = []
                while i < end and tokens[i].kind == "ID" and tokens[i].text in MODIFIER_WORDS:
                    acc_mods.append(tokens[i].text)
                    i += 1
                if i < end and tokens[i].kind == "ID" and tokens[i].text == "get":
                    j = skip_ws_nl(tokens, i + 1, end)
                    if j < end and tokens[j].kind == "SYM" and tokens[j].text == "(":
                        i = match_balanced(tokens, j, end, "(", ")")
                        i = skip_ws_nl(tokens, i, end)
                        if i < end and tokens[i].kind == "SYM" and tokens[i].text == "{":
                            i = match_balanced(tokens, i, end, "{", "}")
                        elif i < end and tokens[i].kind == "SYM" and tokens[i].text == "=":
                            i += 1
                            g_start = i
                            i = skip_expression(tokens, i, end)
                            getter_expr = tokens[g_start:i]
                        continue
                elif i < end and tokens[i].kind == "ID" and tokens[i].text == "set":
                    j = skip_ws_nl(tokens, i + 1, end)
                    if any(m in ("private", "internal", "protected") for m in acc_mods):
                        setter_restricted = True
                    if j < end and tokens[j].kind == "SYM" and tokens[j].text == "(":
                        i = match_balanced(tokens, j, end, "(", ")")
                        i = skip_ws_nl(tokens, i, end)
                        if i < end and tokens[i].kind == "SYM" and tokens[i].text == "{":
                            i = match_balanced(tokens, i, end, "{", "}")
                        elif i < end and tokens[i].kind == "SYM" and tokens[i].text == "=":
                            i += 1
                            i = skip_expression(tokens, i, end)
                    else:
                        i = j
                    continue
                i = saved
                break

            if vis == "internal" and enclosing_class_name:
                internal_members_by_class.setdefault(enclosing_class_name, set()).add(simple_name)

            if is_public:
                effective_kw = "val" if (kw == "var" and setter_restricted) else kw
                if prop_type is None:
                    prop_type = infer_type_from_expr(init_toks or getter_expr, fallback_receiver=receiver, known_funs=known_funs, known_types=known_types)
                const_prefix = "const " if "const" in modifiers else ""
                inline_init = join_tokens(init_toks) if ("const" in modifiers and init_toks) else None
                type_suffix = f": {prop_type}" if prop_type else ""
                hdr = f"{const_prefix}{effective_kw} {type_params}{prop_name}{type_suffix}"
                if inline_init is not None:
                    hdr += f" = {inline_init}"
                decls.append(Decl(kind=effective_kw, name=simple_name, header=hdr, kdoc=kdoc, annotations=kept_anns, inline_init=inline_init))
            continue

    return decls


def shorten_defaults(param: str) -> str:
    """Shortens repeated prefixes and applies StarUI's public StarUIBuilder typealias."""
    return (
        param
        .replace("StarUITheme.current.", "theme.")
        .replace("Global.getSettings().", "settings.")
        .replace("TooltipMakerAPI.TooltipLocation", "TooltipLocation")
        .replace("ButtonAPI.UICheckboxSize", "UICheckboxSize")
        .replace("(@StarUIDsl CustomPanelAPI).() -> Unit", "StarUIBuilder")
    )
def pack_params(pad: str, base: str, params: List[str], suffix: str, comment: Optional[str]) -> List[str]:
    """Formats a parameter list onto 1 line if <= MAX_LINE, else wraps compactly with 2-space continuation."""
    params = [shorten_defaults(p) for p in params]
    one = f"{pad}{base}({', '.join(params)}){suffix}"
    if len(one) <= MAX_LINE:
        if comment and len(one) + len(comment) + 5 <= MAX_LINE + 8:
            return [f"{one}  // {comment}"]
        return [one]
    lines: List[str] = []
    cont_pad = pad + "  "
    cur = f"{pad}{base}("
    for idx, p in enumerate(params):
        sep = ", " if idx < len(params) - 1 else ""
        piece = p + sep
        if cur != f"{pad}{base}(" and cur != cont_pad and len(cur) + len(piece) > MAX_LINE:
            lines.append(cur.rstrip())
            cur = cont_pad + piece
        else:
            cur += piece
    closing = f"){suffix}"
    if len(cur) + len(closing) <= MAX_LINE + 12:
        lines.append(cur + closing)
    else:
        lines.append(cur.rstrip())
        lines.append(f"{pad}{closing}")
    return lines


def pack_simple_lines(pad: str, items: List[str]) -> List[str]:
    """Packs short semicolon-separated declarations onto wrapped lines up to MAX_LINE."""
    lines: List[str] = []
    cur = pad
    for idx, item in enumerate(items):
        sep = "; " if idx < len(items) - 1 else ""
        piece = item + sep
        if cur != pad and len(cur) + len(piece) > MAX_LINE:
            lines.append(cur.rstrip().rstrip(";"))
            cur = pad + piece
        else:
            cur += piece
    if cur.strip():
        lines.append(cur.rstrip().rstrip(";"))
    return lines


def format_decl(d: Decl, indent: int = 0, emit_comments: bool = True) -> List[str]:
    pad = "  " * indent
    lines: List[str] = []
    comment = d.kdoc if emit_comments else None

    for ann in d.annotations:
        lines.append(f"{pad}{ann}")

    if d.kind in ("typealias", "val", "var"):
        one = f"{pad}{d.header}"
        if comment and d.kind == "typealias" and len(one) + len(comment) + 5 <= MAX_LINE + 8:
            lines.append(f"{one}  // {comment}")
        else:
            lines.append(one)
        return lines

    if d.kind in ("fun", "constructor"):
        ret = f": {d.return_type}" if d.return_type else ""
        if not d.params:
            one = f"{pad}{d.header}(){ret}"
            if comment and len(one) + len(comment) + 5 <= MAX_LINE + 12:
                lines.append(f"{one}  // {comment}")
            else:
                lines.append(one)
        else:
            lines.extend(pack_params(pad, d.header, d.params, ret, comment))
        return lines

    if d.kind == "enum":
        st = f" : {d.supertypes}" if d.supertypes else ""
        if not d.children and d.enum_entries:
            entries_str = ", ".join(d.enum_entries)
            one = f"{pad}{d.header}{st} {{ {entries_str} }}"
            if len(one) <= MAX_LINE:
                if comment and len(one) + len(comment) + 5 <= MAX_LINE + 12:
                    lines.append(f"{one}  // {comment}")
                else:
                    lines.append(one)
                return lines
        lines.append(f"{pad}{d.header}{st} {{")
        if d.enum_entries:
            cur = f"{pad}  "
            for idx, entry in enumerate(d.enum_entries):
                sep = ", " if idx < len(d.enum_entries) - 1 else (";" if d.children else "")
                piece = entry + sep
                if cur.strip() and len(cur) + len(piece) > MAX_LINE:
                    lines.append(cur.rstrip())
                    cur = f"{pad}  " + piece
                else:
                    cur += piece
            if cur.strip():
                lines.append(cur.rstrip())
        for child in d.children:
            lines.extend(format_decl(child, indent + 1, emit_comments=False))
        lines.append(f"{pad}}}")
        return lines

    st = f" : {d.supertypes}" if d.supertypes else ""
    if not d.children:
        if d.params:
            lines.extend(pack_params(pad, d.header, d.params, st, comment))
        else:
            one = f"{pad}{d.header}{st}"
            if comment and len(one) + len(comment) + 5 <= MAX_LINE + 12:
                lines.append(f"{one}  // {comment}")
            else:
                lines.append(one)
        return lines

    # Inline single-line body for tiny interfaces/objects (e.g. StatGridScope, CostDisplayScope, TableColumn, Anchor aligners)
    if not d.params and all(c.kind in ("fun", "val", "var") and not c.children and not c.annotations for c in d.children):
        child_sigs = []
        for c in d.children:
            if c.kind == "fun":
                ret = f": {c.return_type}" if c.return_type else ""
                child_sigs.append(f"{c.header}({', '.join(c.params)}){ret}")
            else:
                child_sigs.append(c.header)
        one_body = f"{pad}{d.header}{st} {{ {'; '.join(child_sigs)} }}"
        if len(one_body) <= MAX_LINE:
            lines.append(one_body)
            return lines

    child_comments = False
    if d.params:
        lines.extend(pack_params(pad, d.header, d.params, f"{st} {{", comment))
    else:
        one = f"{pad}{d.header}{st} {{"
        if comment and indent == 0 and len(one) + len(comment) + 5 <= MAX_LINE + 12:
            lines.append(f"{one}  // {comment}")
        else:
            lines.append(one)

    # Pack consecutive simple val/var runs and consecutive short 0-1 param fun runs cleanly inside classes/objects
    idx = 0
    while idx < len(d.children):
        c = d.children[idx]
        if c.kind in ("val", "var") and not c.annotations and c.inline_init is None:
            run: List[str] = []
            while idx < len(d.children):
                cc = d.children[idx]
                if cc.kind in ("val", "var") and not cc.annotations and cc.inline_init is None:
                    run.append(cc.header)
                    idx += 1
                else:
                    break
            if len(run) >= 2:
                lines.extend(pack_simple_lines(pad + "  ", run))
            else:
                lines.append(f"{pad}  {run[0]}")
            continue
        if c.kind == "fun" and not c.annotations and len(c.params) <= 2 and len(c.header) + sum(len(p) for p in c.params) <= 78:
            frun: List[str] = []
            while idx < len(d.children):
                cc = d.children[idx]
                if cc.kind == "fun" and not cc.annotations and len(cc.params) <= 2 and len(cc.header) + sum(len(p) for p in cc.params) <= 78:
                    ret = f": {cc.return_type}" if cc.return_type else ""
                    ps = ", ".join(shorten_defaults(p) for p in cc.params)
                    frun.append(f"{cc.header}({ps}){ret}")
                    idx += 1
                else:
                    break
            if len(frun) >= 2:
                lines.extend(pack_simple_lines(pad + "  ", frun))
            else:
                lines.extend(format_decl(c, indent + 1, emit_comments=child_comments))
            continue
        lines.extend(format_decl(c, indent + 1, emit_comments=child_comments))
        idx += 1
    lines.append(f"{pad}}}")
    return lines


def read_version() -> str:
    with open(os.path.join(ROOT, "mod_info.json"), encoding="utf-8") as f:
        text = "\n".join(l for l in f.read().splitlines() if not l.lstrip().startswith("#"))
    return json.loads(text)["version"]


def collect_public_api() -> dict:
    by_pkg: dict = {pkg: [] for pkg in PACKAGE_ORDER}
    for dirpath, dirnames, filenames in os.walk(SRC):
        rel = os.path.relpath(dirpath, SRC)
        top = rel.split(os.sep)[0]
        if top in SKIP_DIRS:
            dirnames[:] = []
            continue
        dirnames.sort()
        pkg = "org.starficz.starui" if rel == "." else "org.starficz.starui." + rel.replace(os.sep, ".")
        for name in sorted(filenames):
            if not name.endswith(".kt"):
                continue
            full = os.path.join(dirpath, name)
            with open(full, encoding="utf-8") as f:
                src = f.read()
            tokens = tokenize(src)
            decls = parse_declarations(tokens, 0, len(tokens), in_class=False)
            if not decls:
                continue
            by_pkg.setdefault(pkg, []).append((name, decls))
    return by_pkg


def render_markdown() -> str:
    version = read_version()
    by_pkg = collect_public_api()

    out: List[str] = []
    out.append(f"# StarUILib {version} - Public API Cheatsheet")
    out.append("")
    out.append(
        "Auto-generated from `src/org/starficz/starui/` by `scripts/gen_api_signatures.py`. "
        "Exact parameter names, types, defaults (`theme` = `StarUITheme.current`, `settings` = `Global.getSettings()`, `TooltipLocation` = `TooltipMakerAPI.TooltipLocation`, `UICheckboxSize` = `ButtonAPI.UICheckboxSize`), and return types; "
        "see `api/org/starficz/starui/` (skill) or `src/` (install) for full KDoc."
    )
    out.append("")
    pkg_links = " | ".join(
        f"[`{pkg.replace('org.starficz.', '')}`](#{pkg.replace('.', '')})"
        for pkg in PACKAGE_ORDER if by_pkg.get(pkg)
    )
    out.append(f"**Packages:** {pkg_links}")
    out.append("")

    for pkg in PACKAGE_ORDER:
        files = by_pkg.get(pkg, [])
        if not files:
            continue
        out.append(f"## `{pkg}`")
        out.append("")
        out.append("```kotlin")
        out.append(f"package {pkg}")
        for fname, decls in files:
            out.append(f"// {fname}")
            idx = 0
            while idx < len(decls):
                d = decls[idx]
                if d.kind in ("val", "var") and not d.annotations and d.inline_init is None:
                    run: List[str] = []
                    while idx < len(decls) and decls[idx].kind in ("val", "var") and not decls[idx].annotations and decls[idx].inline_init is None:
                        run.append(decls[idx].header)
                        idx += 1
                    if len(run) >= 2:
                        out.extend(pack_simple_lines("", run))
                    else:
                        out.extend(format_decl(d, indent=0, emit_comments=False))
                    continue
                if d.kind == "fun" and fname in ("UIExtensions.kt", "EventModifiers.kt", "LayoutModifiers.kt", "VisualModifiers.kt", "Modifier.kt") and not d.annotations and len(d.params) <= 2 and len(d.header) + sum(len(p) for p in d.params) <= 80:
                    frun: List[str] = []
                    while idx < len(decls):
                        dd = decls[idx]
                        if dd.kind == "fun" and not dd.annotations and len(dd.params) <= 2 and len(dd.header) + sum(len(p) for p in dd.params) <= 80:
                            ret = f": {dd.return_type}" if dd.return_type else ""
                            ps = ", ".join(shorten_defaults(p) for p in dd.params)
                            frun.append(f"{dd.header}({ps}){ret}")
                            idx += 1
                        else:
                            break
                    if len(frun) >= 2:
                        out.extend(pack_simple_lines("", frun))
                    else:
                        out.extend(format_decl(d, indent=0, emit_comments=False))
                    continue
                out.extend(format_decl(d, indent=0, emit_comments=False))
                idx += 1
        out.append("```")
        out.append("")

    return "\n".join(out).rstrip() + "\n"


def generate(write: bool = True) -> Tuple[str, str]:
    content = render_markdown()
    if write:
        with open(OUT_ROOT_MD, "w", encoding="utf-8", newline="\n") as f:
            f.write(content)
    return content, OUT_ROOT_MD


def check() -> bool:
    expected = render_markdown()
    if not os.path.isfile(OUT_ROOT_MD):
        print("API_CHECK_FAILED: missing API.md", file=sys.stderr)
        return False
    with open(OUT_ROOT_MD, encoding="utf-8") as f:
        actual = f.read().replace("\r\n", "\n")
    if actual != expected:
        print("API_CHECK_FAILED: stale API.md (run `python scripts/gen_api_signatures.py`)", file=sys.stderr)
        return False
    return True


def main() -> None:
    p = argparse.ArgumentParser(description="Generate or verify StarUILib public API signature cheatsheet.")
    p.add_argument("--check", action="store_true", help="Exit non-zero if API.md is missing or stale.")
    args = p.parse_args()
    if args.check:
        if not check():
            sys.exit(1)
        print("API.md up to date.")
        return
    content, out_path = generate(write=True)
    line_count = content.count("\n")
    byte_count = len(content.encode("utf-8"))
    print(f"Generated {os.path.relpath(out_path, ROOT)} ({line_count} lines, {byte_count} bytes)")


if __name__ == "__main__":
    main()
