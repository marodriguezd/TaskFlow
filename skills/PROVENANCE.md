# Provenance

Vendored 2026-12-20 by the maintainer's order: this set is part of
the project (AGENTS.md, section 7 "The project's skill set"), not an
external extra. Licences were verified against each source
repository's own licence file at vendoring time, and each source is
pinned at its newest current revision. The set is deliberately lean:
every skill in it names work this project actually does (JUnit 6
suite, Gradle 9 build, jpackage packaging, Javadoc, release notes,
ADRs, PR review, git protocol). The JavaFX-shaped hole is documented
below, not papered over.

| Skills | Source | Revision | Licence |
|---|---|---|---|
| java-junit, java-development, java-docs | https://github.com/github/awesome-copilot | ccf3a00b8ff9e1f885aa0b6d6599d04ec11d226b | MIT (LICENSE.github-awesome-copilot) |
| gradle-best-practices, gradle-wrapper-upgrade | https://github.com/gradle/gradle-skills | 02d98d4ed55c422fd718aa909aa0c2fab3519c83 | Apache-2.0 (LICENSE.gradle-skills) |
| architecture-decision-records, changelog-automation, code-review-excellence, git-advanced-workflows, avoid-ai-writing | https://github.com/wshobson/agents | ec7a90c03fcb6a453bf79e14de611b23d04c1c53 | MIT (LICENSE.wshobson-agents) |

Why these three sources carry the set:

- `java-junit` is the only skill found that treats **JUnit 6 and
  Gradle 9** as first-class (launcher requirement, 5-vs-6 table,
  JaCoCo, PIT), and its guardrails restate this repo's own section 6
  (never weaken, delete or `@Disabled` a failing test).
- `java-development` is framework-free Java — Gradle/Maven wrappers,
  Spotless, `-Xlint`, jlink/**jpackage** — this project's toolchain
  described back to it. `java-docs` adds small, honest Javadoc
  discipline from the same source.
- `gradle-best-practices` is the Gradle organisation's own audit
  catalog (48 practices) for Gradle build scripts, current against
  Gradle 9; `gradle-wrapper-upgrade` covers deliberate wrapper bumps
  from the same source.
- The five wshobson skills are the stack-agnostic layer that maps
  onto this repo's recurring non-code work: ADRs (the fleet's
  self-starting-repo standard), the `RELEASE_NOTES.md` changelog
  practice, PR review, the git-over-SSH merge protocol, and the
  fleet docs standard's no-AI-slop rule for the six READMEs and the
  release notes.

Notes on what is deliberately not in this set:

- **JohannesRabauer/javafx-skills** is content-wise the best JavaFX
  match in existence — a 31-skill collection (TestFX, 
javafx.concurrent, theming, application lifecycle, runtime
  localization) for JavaFX 21+. But the repository publishes **no
  licence file at all** (checked the full tree and the GitHub API),
  so it cannot be vendored under the licence-verification rule. It
  is the first candidate to re-vendor if a licence appears;
  re-check on every skills pass.
- **wshobson/agents has no Java-stack skill.** Across its 186
  SKILL.md files there is no JavaFX, JUnit or Gradle skill; its only
  Java artifact is the `java-pro` *agent* (not a vendoring
  artifact) — a Spring Boot 3.x / microservices / WebFlux / JPA
  persona, the wrong shape for this app on every axis. Considered
  and rejected; what this source contributes here is the agnostic
  layer above.
- **Spring/web-backend Java skills** — awesome-copilot's own
  `java-springboot`, `create-spring-boot-java-project`,
  `java-hibernate-jpa`, `java-testcontainers` and
  `javax-to-jakarta-migration`; affaan-m/ECC's
  `java-coding-standards` (self-described "for Spring Boot and
  Quarkus services"); Jeffallan's `java-architect` (Spring Boot 3
  microservices). Server frameworks this desktop app does not use.
- **`wcag-audit-patterns`** (wshobson/agents) is excluded: its
  catalogue, checks and remediation are HTML/ARIA-specific. The
  fleet vendors it in the web projects, where it fits; JavaFX's
  accessibility API is a different surface and this repo has no web
  UI to audit.
- **`sql-optimization-patterns`** (wshobson/agents) is excluded:
  its index/query core transfers to SQLite, but roughly a third is
  PostgreSQL-server material (`EXPLAIN ANALYZE`, GIN/JSONB
  indexes, `pg_stat_*` monitoring) that does not exist in embedded
  SQLite. Not vendored rather than vendored half-wrong.
- **`error-handling-patterns` and `debugging-strategies`**
  (wshobson/agents) are excluded: sound doctrine, but the worked
  examples and tooling are Python/web (cProfile, Browser DevTools,
  Lighthouse), with no JVM tooling named. The JVM ground is covered
  by the Java skills above and this repo's own rules.
- **decebals/claude-code-java `test-quality`** (MIT, verified) is
  the second choice for testing only: JUnit 5 and Maven-era, where
  `java-junit` also covers JUnit 6 and Gradle 9.
- **DongZY0617/javafx-skill** (Apache-2.0, verified) is excluded on
  fitness, not licence: a Chinese-language interlocking pipeline of
  role skills exchanging JSON handoff files, one of them aligning
  UI to the RuoYi enterprise framework — not vendorable as a clean
  à-la-carte set.
- **pluginagentmarketplace/custom-plugin-java** is excluded on
  licence alone: its LICENSE is a custom "All Rights Reserved"
  text, not an open licence.
- **JetBrains/skills `gradle-kotlin-dsl-doctor`** is excluded: no
  verifiable licence in that repo for the skill, and it is framed
  for Kotlin + Spring builds; this build is Java.
- **anthropics/skills** contributes nothing: its 19 skills are
  docs/web/office only — zero Java/JVM/desktop content.
- **Deferred, not excluded**: `notarized-javafx-macos`
  (brunoborges/fx2048, GPL-3.0 — the same licence as this project)
  is the only end-to-end macOS signing/notarisation skill found;
  its value arrives when the owner holds an Apple Developer
  identity, so it is vendor-when-ready. Likewise
  awesome-copilot's `java-upgrade` becomes relevant only when a
  JDK 21 -> 25 move is planned.

Update by re-vendoring from upstream and bumping the revision here;
do not edit a vendored skill in place — local adaptations belong in
AGENTS.md or in a project-owned skill under a different name.
