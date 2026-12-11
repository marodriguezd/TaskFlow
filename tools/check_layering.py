#!/usr/bin/env python3
"""Deterministic guardrail for the layering rules in AGENTS.md (architecture).

Scans the imports (and, where stated, the type references) of every Java source
under src/main/java/io/github/marodriguezd/taskflow and fails if a layer reaches
across its boundary:

- domain/   imports only java.*, its own package and taskflow.util.*
- util/     imports only java.*
- ui/       never references java.sql, org.xerial, DatabaseManager or any Sqlite*
            implementation (repository interfaces are the only persistence contact)
- service/  never references java.sql, org.xerial, DatabaseManager or Sqlite*;
            javafx imports are allowed only in SoundService (media playback seam)
- persistence/ never imports javafx.*

Exit code 0 = layering intact, 1 = at least one violation (listed on stdout).
Standard library only; safe to run from any working directory.
"""

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "src" / "main" / "java" / "io" / "github" / "marodriguezd" / "taskflow"

IMPORT_RE = re.compile(r"^\s*import\s+(?:static\s+)?([\w.]+)", re.MULTILINE)
WORD_RE = {name: re.compile(rf"\b{name}\b") for name in ("DatabaseManager",)}
SQLITE_RE = re.compile(r"\bSqlite\w*")


def imports_of(text):
    return IMPORT_RE.findall(text)


def check_file(path):
    rel = path.relative_to(SRC)
    layer = rel.parts[0] if len(rel.parts) > 1 else "(root)"
    text = path.read_text(encoding="utf-8")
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
        if WORD_RE["DatabaseManager"].search(text):
            problems.append("references DatabaseManager (UI goes through services/interfaces)")
        if SQLITE_RE.search(text):
            problems.append("references a Sqlite* implementation (interfaces only)")
    elif layer == "service":
        forbid_import("java.sql", "services must not touch JDBC")
        forbid_import("org.xerial", "services must not touch the SQLite driver")
        if WORD_RE["DatabaseManager"].search(text):
            problems.append("references DatabaseManager (services use repository interfaces)")
        if SQLITE_RE.search(text):
            problems.append("references a Sqlite* implementation (interfaces only)")
        if path.name != "SoundService.java":
            forbid_import("javafx.", "javafx in service is limited to SoundService")
    elif layer == "persistence":
        forbid_import("javafx.", "persistence must not depend on JavaFX")

    return [f"{rel}: {p}" for p in problems]


def main():
    files = sorted(SRC.rglob("*.java"))
    if not files:
        print(f"check_layering: no Java sources found under {SRC}")
        return 1
    violations = []
    for f in files:
        violations.extend(check_file(f))
    if violations:
        print(f"check_layering: {len(violations)} layering violation(s):")
        for v in violations:
            print(f"  - {v}")
        return 1
    print(f"check_layering: OK ({len(files)} files, layering intact)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
