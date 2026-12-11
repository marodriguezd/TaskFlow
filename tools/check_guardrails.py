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
  D. Log privacy — no log statement interpolates task names or filesystem paths
     (denylist of accessor tokens inside logger calls, checked per line).

Exit code 0 = all guardrails hold, 1 = at least one violation (listed on stdout).
Standard library only; safe to run from any working directory.
"""

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "src" / "main" / "java" / "io" / "github" / "marodriguezd" / "taskflow"

IMPORT_RE = re.compile(r"^\s*import\s+(?:static\s+)?([\w.]+)", re.MULTILINE)
DATABASE_MANAGER_RE = re.compile(r"\bDatabaseManager\b")
SQLITE_RE = re.compile(r"\bSqlite\w*")
OS_PROPERTY_RE = re.compile(r'System\.getProperty\("os\.(name|arch)"')
NEW_STAGE_RE = re.compile(r"new\s+Stage\s*\(")
LOG_CALL_RE = re.compile(r"\b(?:log|logger|LOGGER)\.(?:info|warn|error|debug|trace)\s*\(")
LOG_FORBIDDEN_TOKENS = ("getName()", "getDataDirectory", "getPath()", "toAbsolutePath()")

OS_ALLOWED = {"service/PlatformService.java", "TaskFlowLauncher.java"}
STAGE_ALLOWED = {"ui/dialog/DialogChrome.java"}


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
                or imp.startswith("io.github.marodriguezd.taskflow.domain.")
                or imp.startswith("io.github.marodriguezd.taskflow.util.")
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


def check_file(path):
    rel = path.relative_to(SRC)
    rel_posix = rel.as_posix()
    text = path.read_text(encoding="utf-8")
    problems = [f"[layering] {p}" for p in check_layering(path, rel, text)]

    if OS_PROPERTY_RE.search(text) and rel_posix not in OS_ALLOWED:
        problems.append("[os] reads os.name/os.arch outside PlatformService/TaskFlowLauncher")
    if NEW_STAGE_RE.search(text) and rel_posix not in STAGE_ALLOWED:
        problems.append("[dialog] creates a Stage outside DialogChrome")
    for lineno, line in enumerate(text.splitlines(), start=1):
        if LOG_CALL_RE.search(line):
            for token in LOG_FORBIDDEN_TOKENS:
                if token in line:
                    problems.append(f"[log] line {lineno}: log statement uses {token}")
    return [f"{rel_posix}: {p}" for p in problems]


def main():
    files = sorted(SRC.rglob("*.java"))
    if not files:
        print(f"check_guardrails: no Java sources found under {SRC}")
        return 1
    violations = []
    for f in files:
        violations.extend(check_file(f))
    if violations:
        print(f"check_guardrails: {len(violations)} violation(s):")
        for v in violations:
            print(f"  - {v}")
        return 1
    print(f"check_guardrails: OK ({len(files)} files, all guardrails hold)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
