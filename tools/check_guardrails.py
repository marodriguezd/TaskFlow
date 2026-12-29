#!/usr/bin/env python3
"""Deterministic guardrails for the mechanized rules in AGENTS.md.

Sections:
  A. Layering — ui -> service -> persistence/domain; domain/util framework-free;
     javafx in service limited to SoundService; ui never touches JDBC/DatabaseManager/
     Sqlite* implementations; persistence never imports javafx.
  B. OS confinement — OS detection (os.name / os.arch) only in PlatformService and in
     the TaskFlowLauncher entry point (Linux GTK backend selection).
  C. Dialog chrome — `new Stage(` only inside ui/dialog/DialogChrome.java; every
     dialog goes through the shared chrome.
  D. Log privacy — no log statement interpolates task names or full filesystem
     paths. A file's base name is fine (File.getName() / Path.getFileName() on a
     File/Path receiver); .getName()/.name() on a domain record (the sanctioned
     exception is .name().length(): a name's length is metadata, not content),
     a whole Task /
     HistoryItem / File / Path value passed as a log argument (its toString
     leaks the name or the absolute path), and path-revealing accessors
     (getDataDirectory, getPath(), toAbsolutePath()) are violations. Logger
     calls are extracted as full argument spans (parenthesis matching over the
     source with string/char literals blanked).
  E. Interface Javadoc — every public method declared in a production
     interface carries a Javadoc comment (the mechanized rule of the Junior
     standard, AGENTS.md §8). Interface members are implicitly public unless
     declared `private`; constants and nested types are out of scope. The
     source is scanned once with literals and comments blanked (offsets and
     newlines preserved), so braces inside Javadoc ({@code ...}) or strings
     cannot disturb the member splitting.

Exit code 0 = all guardrails hold, 1 = at least one violation (listed on stdout).
Standard library only; safe to run from any working directory.
"""

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PACKAGE = Path("com") / "marodriguezd" / "taskflow"
MODULES = ("app", "domain", "persistence", "service", "ui", "util")
SRC_ROOTS = [ROOT / m / "src" / "main" / "java" / PACKAGE for m in MODULES]

IMPORT_RE = re.compile(r"^\s*import\s+(?:static\s+)?([\w.]+)", re.MULTILINE)
DATABASE_MANAGER_RE = re.compile(r"\bDatabaseManager\b")
SQLITE_RE = re.compile(r"\bSqlite\w*")
OS_PROPERTY_RE = re.compile(r'System\.getProperty\("os\.(name|arch)"')
NEW_STAGE_RE = re.compile(r"new\s+Stage\s*\(")
LOG_CALL_RE = re.compile(r"\b(?:log|logger|LOGGER)\.(?:info|warn|error|debug|trace)\s*\(")
LOG_PATH_TOKENS = ("getDataDirectory", "getPath()", "toAbsolutePath()")
FILE_DECL_RE = re.compile(r"\b(?:File|Path)\s+(\w+)")
OPT_FILE_DECL_RE = re.compile(r"\bOptional<(?:File|Path)>\s+(\w+)")
DOMAIN_DECL_RE = re.compile(r"\b(?:Task|HistoryItem)\s+(\w+)")
GET_NAME_RE = re.compile(r"(\w+)\.getName\(\)")
NAME_ACCESSOR_RE = re.compile(r"(\w+)\.name\(\)")
TEXT_BLOCK_RE = re.compile(r'"""(?:\\.|[^\\])*?"""', re.DOTALL)
STRING_LITERAL_RE = re.compile(r'"(?:\\.|[^"\\])*"')
CHAR_LITERAL_RE = re.compile(r"'(?:\\.|[^'\\])*'")


def blank_literal(match):
    return "".join("\n" if c == "\n" else " " for c in match.group(0))


def blank_literals(text):
    text = TEXT_BLOCK_RE.sub(blank_literal, text)
    text = STRING_LITERAL_RE.sub(blank_literal, text)
    return CHAR_LITERAL_RE.sub(blank_literal, text)


def check_log_privacy(text):
    """Section D over full logger-call spans; literals are blanked first so a
    message string can neither hide a violation nor cause a false positive."""
    stripped = blank_literals(text)
    file_vars = set(FILE_DECL_RE.findall(stripped))
    opt_file_vars = set(OPT_FILE_DECL_RE.findall(stripped))
    domain_vars = set(DOMAIN_DECL_RE.findall(stripped))
    problems = []
    for match in LOG_CALL_RE.finditer(stripped):
        depth = 0
        i = match.end() - 1  # the opening parenthesis
        while i < len(stripped):
            if stripped[i] == "(":
                depth += 1
            elif stripped[i] == ")":
                depth -= 1
                if depth == 0:
                    break
            i += 1
        span = stripped[match.start() : i + 1]
        lineno = stripped.count("\n", 0, match.start()) + 1
        for token in LOG_PATH_TOKENS:
            if token in span:
                problems.append(f"[log] line {lineno}: log statement uses {token}")
        for m in GET_NAME_RE.finditer(span):
            if m.group(1) not in file_vars:
                problems.append(
                    f"[log] line {lineno}: .getName() on non-file receiver '{m.group(1)}'"
                    " (task names must not be logged; file base names are allowed)"
                )
        for m in NAME_ACCESSOR_RE.finditer(span):
            if m.group(1) in domain_vars and not span[m.end() :].startswith(".length()"):
                problems.append(
                    f"[log] line {lineno}: .name() of domain record '{m.group(1)}'"
                    " in a log statement"
                )
        for var in sorted(opt_file_vars):
            if re.search(rf"\b{re.escape(var)}\.get\(\)(?!\s*\.)", span):
                problems.append(
                    f"[log] line {lineno}: log statement passes whole '{var}.get()'"
                    " (its toString leaks a full path; log the file base name instead)"
                )
        for var in sorted(file_vars | domain_vars):
            if re.search(rf"\b{re.escape(var)}\b(?!\s*\.)", span):
                problems.append(
                    f"[log] line {lineno}: log statement passes whole '{var}'"
                    " (its toString leaks a task name or a full path; log ids,"
                    " event types or file base names instead)"
                )
    return problems

OS_ALLOWED = {"service/PlatformService.java", "TaskFlowLauncher.java"}
STAGE_ALLOWED = {"ui/dialog/DialogChrome.java"}

INTERFACE_DECL_RE = re.compile(r"\binterface\s+(\w+)")
TYPE_DECL_RE = re.compile(r"\b(?:interface|class|enum|record)\s+\w+")
ANNOTATION_RE = re.compile(r"@[\w.]+")


def scan_source(text):
    """One pass over the source returning (structural, javadoc_spans).

    structural is the source with string/char/text-block literals and all
    comments blanked to spaces (newlines and offsets preserved), so brace and
    parenthesis matching over it cannot be disturbed by literal or comment
    content. javadoc_spans lists the (start, end) offsets of the Javadoc
    comments in the original text."""
    out = list(text)
    javadoc_spans = []
    i, n = 0, len(text)

    def blank(start, end):
        for k in range(start, end):
            if out[k] != "\n":
                out[k] = " "

    while i < n:
        c = text[i]
        if c == "/" and text.startswith("//", i):
            j = text.find("\n", i)
            end = n if j == -1 else j
            blank(i, end)
            i = end
        elif c == "/" and text.startswith("/*", i):
            j = text.find("*/", i + 2)
            end = n if j == -1 else j + 2
            if text.startswith("/**", i) and not text.startswith("/**/", i):
                javadoc_spans.append((i, end))
            blank(i, end)
            i = end
        elif c == '"' and text.startswith('"""', i):
            j = i + 3
            while j < n and not text.startswith('"""', j):
                j += 2 if text[j] == "\\" else 1
            end = min(n, j + 3)
            blank(i, end)
            i = end
        elif c in "\"'":
            j = i + 1
            while j < n and text[j] != c and text[j] != "\n":
                j += 2 if text[j] == "\\" else 1
            end = min(n, j + 1)
            blank(i, end)
            i = end
        else:
            i += 1
    return "".join(out), javadoc_spans


def matching_brace(structural, open_idx):
    depth = 0
    for i in range(open_idx, len(structural)):
        if structural[i] == "{":
            depth += 1
        elif structural[i] == "}":
            depth -= 1
            if depth == 0:
                return i
    return len(structural) - 1


def strip_annotations(head):
    """Blank annotations (with any argument list) in a member head to spaces,
    preserving offsets and newlines, so the first '(' left is the method's own
    parameter list and positions still match the original head."""
    out = list(head)
    i = 0
    while i < len(head):
        m = ANNOTATION_RE.match(head, i) if head[i] == "@" else None
        if m is None:
            i += 1
            continue
        end = m.end()
        j = end
        while j < len(head) and head[j] in " \t\r\n":
            j += 1
        if j < len(head) and head[j] == "(":
            depth = 0
            while j < len(head):
                if head[j] == "(":
                    depth += 1
                elif head[j] == ")":
                    depth -= 1
                    if depth == 0:
                        break
                j += 1
            end = j + 1
        for k in range(i, end):
            if out[k] != "\n":
                out[k] = " "
        i = end
    return "".join(out)


def interface_members(structural, body_open, body_close):
    """Yield (start, sig_end) for each member declared directly in an
    interface body: sig_end is just past the terminating ';', or at the '{'
    that opens the member's block (a method body or a nested type). A '{'
    that opens neither (an annotation array value, a constant's array
    initializer) belongs to the member still being read and is skipped."""
    i = body_open + 1
    start = i
    while i < body_close:
        c = structural[i]
        if c == ";":
            yield start, i + 1
            i += 1
            start = i
        elif c == "{":
            close = matching_brace(structural, i)
            head = strip_annotations(structural[start:i])
            if TYPE_DECL_RE.search(head) or "(" in head:
                yield start, i
                i = close + 1
                start = i
            else:
                i = close + 1
        else:
            i += 1


def check_interface_javadoc(text):
    """Section E: every public method of every interface in the file carries
    Javadoc. Nested interfaces are found by the same declaration scan and
    checked against their own body."""
    structural, javadoc_spans = scan_source(text)
    problems = []
    for decl in INTERFACE_DECL_RE.finditer(structural):
        iface = decl.group(1)
        body_open = structural.find("{", decl.end())
        if body_open == -1:
            continue
        body_close = matching_brace(structural, body_open)
        for start, sig_end in interface_members(structural, body_open, body_close):
            head = strip_annotations(structural[start:sig_end])
            if TYPE_DECL_RE.search(head):
                continue  # nested type: an interface is scanned on its own
            paren = head.find("(")
            if paren == -1 or "=" in head[:paren]:
                continue  # a constant, not a method
            if re.search(r"\bprivate\b", head):
                continue  # private interface methods are not public API
            name_match = re.search(r"(\w+)\s*$", head[:paren].rstrip())
            if name_match is None:
                continue
            name = name_match.group(1)
            documented = any(
                start <= span_start and span_end <= start + paren
                for span_start, span_end in javadoc_spans
            )
            if not documented:
                lineno = text.count("\n", 0, start + name_match.start(1)) + 1
                problems.append(
                    f"interface {iface}: public method '{name}' (line {lineno}) has no Javadoc"
                )
    return problems


def imports_of(text):
    return IMPORT_RE.findall(text)


def check_layering(path, rel, text):
    layer = rel.parts[0] if len(rel.parts) > 1 else "(root)"
    imports = imports_of(text)
    problems = []

    def forbid_import(prefix, why):
        for imp in imports:
            if imp.startswith(prefix):
                problems.append(f"imports {imp} ({why})")

    if layer == "domain":
        for imp in imports:
            if not (
                imp.startswith("java.")
                or imp.startswith("com.marodriguezd.taskflow.domain.")
                or imp.startswith("com.marodriguezd.taskflow.util.")
            ):
                problems.append(f"imports {imp} (domain may only use java.* and taskflow.util)")
    elif layer == "util":
        for imp in imports:
            if not imp.startswith("java."):
                problems.append(f"imports {imp} (util may only use java.*)")
    elif layer == "ui":
        forbid_import("java.sql", "UI must not touch JDBC")
        forbid_import("org.xerial", "UI must not touch the SQLite driver")
        if DATABASE_MANAGER_RE.search(text):
            problems.append("references DatabaseManager (UI goes through services/interfaces)")
        if SQLITE_RE.search(text):
            problems.append("references a Sqlite* implementation (interfaces only)")
    elif layer == "service":
        forbid_import("java.sql", "services must not touch JDBC")
        forbid_import("org.xerial", "services must not touch the SQLite driver")
        if DATABASE_MANAGER_RE.search(text):
            problems.append("references DatabaseManager (services use repository interfaces)")
        if SQLITE_RE.search(text):
            problems.append("references a Sqlite* implementation (interfaces only)")
        if path.name != "SoundService.java":
            forbid_import("javafx.", "javafx in service is limited to SoundService")
    elif layer == "persistence":
        forbid_import("javafx.", "persistence must not depend on JavaFX")
    return problems


def check_file(path, src_root):
    rel = path.relative_to(src_root)
    rel_posix = rel.as_posix()
    text = path.read_text(encoding="utf-8")
    problems = [f"[layering] {p}" for p in check_layering(path, rel, text)]

    if OS_PROPERTY_RE.search(text) and rel_posix not in OS_ALLOWED:
        problems.append("[os] reads os.name/os.arch outside PlatformService/TaskFlowLauncher")
    if NEW_STAGE_RE.search(text) and rel_posix not in STAGE_ALLOWED:
        problems.append("[dialog] creates a Stage outside DialogChrome")
    problems.extend(check_log_privacy(text))
    problems.extend(f"[javadoc] {p}" for p in check_interface_javadoc(text))
    return [f"{rel_posix}: {p}" for p in problems]


def main():
    files = sorted(f for root in SRC_ROOTS for f in root.rglob("*.java"))
    if not files:
        print("check_guardrails: no Java sources found under any module source root")
        return 1
    violations = []
    for f in files:
        src_root = next(r for r in SRC_ROOTS if f.is_relative_to(r))
        violations.extend(check_file(f, src_root))
    if violations:
        print(f"check_guardrails: {len(violations)} violation(s):")
        for v in violations:
            print(f"  - {v}")
        return 1
    print(f"check_guardrails: OK ({len(files)} files, all guardrails hold)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
