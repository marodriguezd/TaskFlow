# ADR-0002: Decompose the single project into layer modules

## Status

Accepted (2026-12-20)

## Context

Until now TaskFlow was a single Gradle project: every layer lived as a
package under one `src/` tree, and the one-way layering of AGENTS.md §3
was enforced by a source-scanning guardrail (`tools/check_guardrails.py`
§A). The vendored `gradle-best-practices` catalog flags both halves of
that shape — `no_source_in_root` (sources in the root project) and
`modularize_builds` (one monolithic build) — and the owner chose the
full decomposition over the minimal single-subproject move (option B
over option A, 2026-12-20). A pre-move measurement showed the package
import graph was already a clean DAG (util ← domain ← persistence ←
service ← ui), so no Java code had to change to make the layers into
modules.

## Decision

The build is multi-module. The root project carries shared settings,
the version catalog, the common build conventions and the gauntlet —
and no sources. The layers are Gradle modules wired by project
dependencies: `:util` ← `:domain` ← `:persistence` ← `:service` ←
`:ui`, plus `:app` (entry point, application wiring and packaging),
whose project keeps the product name `taskflow` so the main JAR keeps
its name. Resources live with their consuming module (css/i18n in
`:ui`, the bell sounds in `:service`, icons and `logback.xml` in
`:app`); the JaCoCo gate remains one aggregated bundle rule (≥ 0.45)
over all modules, as it was over the single project.

## Consequences

- The §3 layering is now also a compile boundary: a module cannot
  import a layer it does not declare (e.g. `:persistence` has no
  JavaFX dependency at all). The guardrail keeps covering what the
  compiler cannot see (JDBC/Sqlite* references, JavaFX confinement
  inside `:service`, dialog chrome, log privacy) and scans every
  module's source root.
- The packaged-app tooling verifies resources against the union of the
  packaged JARs instead of a single JAR.
- Per-module builds are faster to iterate, and a future extraction
  (e.g. splitting a layer further) starts from an existing module
  boundary instead of from packages.
