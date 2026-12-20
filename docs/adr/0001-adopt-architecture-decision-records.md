# ADR-0001: Adopt architecture decision records

## Status

Accepted (2026-12-20)

## Context

TaskFlow's rules live in `AGENTS.md`, which states what is in force but
not why: the reasoning behind a structural choice (and the options that
were rejected) survives, if at all, in pull-request descriptions and
release notes. The fleet standard asks every repo to be self-starting —
manual, lints, guardrails, gauntlet and ADRs — and the project's skill
set (vendored 2026-12-20, `skills/PROVENANCE.md`) includes
`architecture-decision-records` for exactly this gap.

## Decision

Architecture decisions are recorded as ADRs under `docs/adr/`, in MADR
format, indexed in that directory's `README.md`. `AGENTS.md` remains
the normative summary of the rules in force; when an ADR and the manual
disagree, the manual wins and the ADR is superseded or corrected in the
same change.

## Consequences

- New structural decisions (storage, packaging, layering, toolchain)
  land with an ADR in the same change that implements them.
- Existing decisions are not retro-documented wholesale; an ADR is
  written for a past decision only when it becomes load-bearing again
  (contested, revisited, or about to be superseded).
- One more document to keep truthful, under the same "docs tell the
  truth" rule as the rest of the repository.
