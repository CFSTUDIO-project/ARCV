#!/usr/bin/env python3
"""Offline sanity checks for the Kotlin/XML sources (NOT a compiler).

  1. delimiter balance, aware of strings, raw strings, ${} templates, comments and char literals
  2. type-like names that are neither imported, declared in this package/file, nor Kotlin defaults
  3. R.<type>.<name> references that have no matching resource
  4. XML well-formedness
Usage: python3 tools/static_check.py
"""
import glob, os, re, sys
from xml.dom import minidom

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "app/src")
problems = 0
def bad(msg):
    global problems; problems += 1; print("  !!", msg)

def balance(path, s):
    pairs = {')': '(', ']': '[', '}': '{'}
    stack = []           # entries: ('(', line) or ('${', line)
    i, n, line = 0, len(s), 1
    ctx = ['code']       # code | str | raw
    while i < n:
        c = s[i]
        if c == '\n': line += 1
        mode = ctx[-1]
        if mode == 'code':
            if s.startswith('//', i):
                j = s.find('\n', i); i = n if j < 0 else j; continue
            if s.startswith('/*', i):
                depth = 1; i += 2
                while i < n and depth:
                    if s.startswith('/*', i): depth += 1; i += 2
                    elif s.startswith('*/', i): depth -= 1; i += 2
                    else:
                        if s[i] == '\n': line += 1
                        i += 1
                continue
            if s.startswith('"""', i): ctx.append('raw'); i += 3; continue
            if c == '"': ctx.append('str'); i += 1; continue
            if c == "'":
                m = re.match(r"'(?:\\.|\\u[0-9a-fA-F]{4}|[^\\'])'", s[i:i+8])
                if m: i += len(m.group(0)); continue
            if c in '([{': stack.append((c, line))
            elif c in ')]}':
                if not stack: bad(f"{path}:{line}: unmatched '{c}'"); return
                o, l0 = stack.pop()
                if o == '${' and c == '}':
                    ctx.pop(); i += 1; continue
                if pairs[c] != o: bad(f"{path}:{line}: '{c}' closes '{o}' opened at line {l0}"); return
            i += 1; continue
        # inside str/raw
        if mode == 'str' and c == '\\': i += 2; continue
        if mode == 'str' and c == '"': ctx.pop(); i += 1; continue
        if mode == 'raw' and s.startswith('"""', i): ctx.pop(); i += 3; continue
        if mode == 'str' and c == '\n': bad(f"{path}:{line}: newline inside string literal"); return
        if c == '$' and i + 1 < n and s[i+1] == '{':
            stack.append(('${', line)); ctx.append('code'); i += 2; continue
        i += 1
    if stack: bad(f"{path}: unclosed '{stack[-1][0]}' from line {stack[-1][1]}")
    if len(ctx) != 1: bad(f"{path}: unterminated string")

DEFAULT_OK = set("""String Int Long Float Double Boolean Char Byte Short Unit Any Nothing Array ArrayList HashMap HashSet LinkedHashMap LinkedHashSet ArrayDeque List Map Set MutableList MutableMap MutableSet Pair Triple Regex RegexOption Comparator Exception IllegalArgumentException IllegalStateException RuntimeException Throwable Error OutOfMemoryError Math StringBuilder Charsets Iterable Collection Sequence Number Enum Comparable Deprecated Suppress Volatile SecurityException UnsupportedOperationException Thread Runnable System Object Class ByteArray CharArray IntArray BooleanArray LongArray Lazy Override Companion Entry Builder Type Unit""".split())

kt = sorted(glob.glob(SRC + "/**/*.kt", recursive=True))
pkg_re = re.compile(r'^package\s+([\w.]+)', re.M)
decl_re = re.compile(r'\b(?:class|interface|object|typealias)\s+(\w+)')
top_re = re.compile(r'\b(?:class|interface|object|typealias)\s+(\w+)|\bfun\s+(?:<[^>]*>\s*)?(?:[\w.<>?]+\.)?([A-Z]\w*)\s*\(|\b(?:val|var)\s+([A-Z]\w*)\b', re.M)
pkg_names = {}
for f in kt:
    s = open(f).read()
    p = pkg_re.search(s).group(1)
    for m in top_re.finditer(s):
        pkg_names.setdefault(p, set()).add(m.group(1) or m.group(2) or m.group(3))

def strip(s):
    s = re.sub(r'/\*.*?\*/', '', s, flags=re.S)
    s = re.sub(r'"""(?:.|\n)*?"""', '""', s)
    s = re.sub(r'"(?:\\.|\$\{[^}]*\}|[^"\\\n])*"', '""', s)
    s = re.sub(r"'(?:\\.|[^\\'])'", "''", s)
    s = re.sub(r'//.*', '', s)
    return s

print(f"Kotlin files: {len(kt)}")
for f in kt:
    rel = os.path.relpath(f, ROOT)
    s = open(f).read()
    balance(rel, s)
    code = strip(s)
    pkg = pkg_re.search(s).group(1)
    imported = set(re.findall(r'^import\s+[\w.]+\.(\w+)\s*$', s, re.M))
    declared = set(decl_re.findall(code)) | pkg_names.get(pkg, set()) | set(m.group(1) or m.group(2) or m.group(3) for m in top_re.finditer(code))
    generics = set(re.findall(r'<\s*(?:reified\s+)?([A-Z]\w*)(?:\s*:[^>]*)?>', code)) | set(re.findall(r'\bfun\s*<\s*([A-Z]\w*)', code))
    enum_entries = set()
    for m in re.finditer(r'enum class \w+[^{]*\{([^;}]*)', code):
        for e in re.findall(r'\b([A-Z][A-Za-z0-9_]*)\b', m.group(1)): enum_entries.add(e)
    unresolved = set()
    for m in re.finditer(r'(?<![\w.@])([A-Z][A-Za-z0-9_]*)\b', code):
        name = m.group(1)
        if name.isupper() and len(name) > 1: continue          # constants / enum entries
        if name in imported or name in declared or name in DEFAULT_OK or name in generics or name in enum_entries: continue
        if len(name) == 1: continue
        unresolved.add(name)
    if unresolved: bad(f"{rel}: unresolved type-like names: {sorted(unresolved)}")

# --- resources
res = set()
for f in glob.glob(SRC + "/main/res/**/*.xml", recursive=True):
    d = os.path.basename(os.path.dirname(f)).split("-")[0]
    res.add((d, os.path.splitext(os.path.basename(f))[0]))
    try: minidom.parse(f)
    except Exception as e: bad(f"{os.path.relpath(f, ROOT)}: not well-formed: {e}")
for f in glob.glob(SRC + "/main/res/values/*.xml"):
    for m in re.finditer(r'<(string|color|style)\s+name="([\w.]+)"', open(f).read()):
        res.add((m.group(1), m.group(2).replace('.', '_')))
for f in kt:
    for m in re.finditer(r'(?<![\w.])R\.(drawable|mipmap|string|xml|color)\.(\w+)', open(f).read()):
        if (m.group(1), m.group(2)) not in res: bad(f"{os.path.relpath(f, ROOT)}: missing resource {m.group(0)}")
mf = minidom.parse(SRC + "/main/AndroidManifest.xml")
for tag in ("activity", "service", "provider"):
    for e in mf.getElementsByTagName(tag):
        name = e.getAttribute("android:name")
        if name.startswith("."):
            cls = name.rsplit(".", 1)[1]
            if not any(re.search(r'\bclass\s+' + cls + r'\b', open(f).read()) for f in kt): bad(f"manifest {tag} {name}: no class {cls} found")
print("PROBLEMS:", problems)
sys.exit(1 if problems else 0)
