# Architecture Decision Records

This directory records the architecture decisions behind TaskFlow, one
file per decision, following the `architecture-decision-records` skill
in `skills/` (MADR format).

- File names: `NNNN-kebab-case-title.md`, numbered in order.
- Statuses: Proposed, Accepted, Deprecated, Superseded by ADR-NNNN.
- A decision that changes is not edited in place: a new ADR supersedes
  the old one, and the old one's status says so.

`AGENTS.md` remains the normative summary of the rules in force; ADRs
record *why* a rule or structure exists — its context, the options
considered and the consequences accepted.

## Index

| ADR | Title | Status |
|---|---|---|
| [0001](0001-adopt-architecture-decision-records.md) | Adopt architecture decision records | Accepted |
| [0002](0002-decompose-into-layer-modules.md) | Decompose the single project into layer modules | Accepted |
