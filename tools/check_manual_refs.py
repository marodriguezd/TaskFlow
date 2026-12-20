#!/usr/bin/env python3
"""Guardrail for AGENTS.md / ABOUT.md honesty: every repository path cited in
backticks in those manuals must exist in the repository.

A token counts as a path citation when it contains '/', has no spaces, is not a
URL or placeholder (no '<', '>', '$'), and either ends in a known file extension,
ends in '/', or lives under a known area (a module's src/ tree, tools/,
.github/, docs/, gradle/). Tokens containing '*' are glob-expanded and must match
at least one entry. Everything else (class names, commands, versions) is ignored.

Exit code 0 = every cited path exists, 1 = at least one dangling citation.
Standard library only; safe to run from any working directory.
"""

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MANUALS = ["AGENTS.md", "ABOUT.md"]
TOKEN_RE = re.compile(r"`([^`\n]+)`")
EXTENSIONS = (
    ".java", ".py", ".kts", ".yml", ".yaml", ".xml", ".properties",
    ".css", ".sql", ".md", ".sh", ".txt", ".json", ".gradle",
)
AREAS = (
    "app/src/", "domain/src/", "persistence/src/", "service/src/", "ui/src/",
    "util/src/", "tools/", ".github/", "docs/", "gradle/",
)


def gitignored_entries():
    """Paths the repository deliberately does not track (build outputs and the
    like). Citing one is legitimate: it names a real location, just an untracked
    one, so existence on disk is not required."""
    entries = set()
    gitignore = ROOT / ".gitignore"
    if gitignore.exists():
        for line in gitignore.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if line and not line.startswith("#") and "*" not in line:
                entries.add(line.lstrip("/"))
    return entries


IGNORED = gitignored_entries()


def is_ignored(token):
    token = token.rstrip("/")
    return any(
        token == entry.rstrip("/") or token.startswith(entry.rstrip("/") + "/")
        for entry in IGNORED
    )


def is_path_citation(token):
    if " " in token or "://" in token or "<" in token or ">" in token or "$" in token:
        return False
    if "/" not in token:
        return False
    if token.endswith("/") or token.endswith(EXTENSIONS):
        return True
    return token.startswith(AREAS)


def main():
    problems = []
    checked = 0
    for name in MANUALS:
        manual = ROOT / name
        if not manual.exists():
            problems.append(f"{name}: manual itself is missing")
            continue
        for token in TOKEN_RE.findall(manual.read_text(encoding="utf-8")):
            if not is_path_citation(token):
                continue
            checked += 1
            if "*" in token:
                if not list(ROOT.glob(token)):
                    problems.append(f"{name}: glob citation matches nothing: {token}")
            elif not (ROOT / token).exists() and not is_ignored(token):
                problems.append(f"{name}: cited path does not exist: {token}")
    if problems:
        print(f"check_manual_refs: {len(problems)} dangling citation(s):")
        for p in problems:
            print(f"  - {p}")
        return 1
    print(f"check_manual_refs: OK ({checked} path citations verified)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
