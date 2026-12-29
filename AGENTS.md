# AGENTS.md — TaskFlow

Manual for coding agents, rewritten 2026-12-11 under the Gauntlet standard. Almost every
rule below is enforced by a machine; the mechanism is cited with its exact path. What no
machine checks is listed once, in §6, as **discipline only** — do not pretend otherwise.

Product: [`ABOUT.md`](ABOUT.md) · Users: [`README.md`](README.md) · Versions: [`RELEASE_NOTES.md`](RELEASE_NOTES.md)

## 1. The Gauntlet

One command, identical locally and in CI:

```bash
./gradlew gauntlet
```

It runs, in order: source guardrails (`tools/check_guardrails.py`) → manual citations
(`tools/check_manual_refs.py`) → Spotless → compile with **all lint warnings as errors** →
full JUnit suite → JaCoCo coverage gate (≥ 45 % bundle lines). CI runs it on every PR
(`.github/workflows/ci.yml`, step “Run the gauntlet (AGENTS.md)”) and before packaging a
release (`.github/workflows/release.yml`). A change is done when the gauntlet is green.
Every run also leaves a timestamped phase log (start/end line per phase, in the root
build directory): the build script's phase actions write it, and both workflows upload
it as a CI artifact on every run, failures included, so a stopped run shows the phase
it stopped in. The log only observes the gauntlet — the command, its checks, their
order and the verdict are unchanged.
Packaging checks (smoke/upgrade/acceptance/data-preservation) run after it in CI.

## 2. Stack (single source of versions: `gradle/libs.versions.toml`)

Java 25 + JavaFX 27.0.1.1 · Gradle 9.9.4 (`gradle/wrapper/gradle-wrapper.properties`) ·
SQLite via `org.xerial:sqlite-jdbc` (WAL) · SLF4J +
Logback (`app/src/main/resources/logback.xml`) · JUnit 6 + AssertJ · Spotless 8.12.0 /
Google Java Format 2.0.0 (AOSP) · `jpackage` + SHA-256-pinned `appimagetool`
(`tools/build-appimage.sh`). Dependency, plugin and tool versions live only in
`gradle/libs.versions.toml`; the build scripts consume them through the `libs`
accessors and must not repeat a version literal. Project version: `version` in
`build.gradle.kts` (only source).

The build is multi-module: the root project carries shared settings and the
gauntlet only, and the code lives in layer modules — `util`, `domain`,
`persistence`, `service`, `ui` — wired by project dependencies, plus `app`
(entry point and packaging). No sources live in the root project.

## 3. Mechanized rules

| Rule | Mechanism |
| --- | --- |
| Layering one-way: `ui` → `service` → `persistence`/`domain`; `persistence` → `domain`; SQL only in `Sqlite*` classes; `ui` never touches JDBC/`DatabaseManager`/`Sqlite*`; `domain`/`util` framework-free; `javafx` in `service` only in `SoundService` | The module graph in `settings.gradle.kts` (project dependencies make the one-way rule a compile boundary) + `tools/check_guardrails.py` §A (gauntlet step 1) |
| OS detection (`os.name`/`os.arch`) only in `service/PlatformService` and the `TaskFlowLauncher` entry point | `tools/check_guardrails.py` §B |
| Stages are created only via `ui/dialog/DialogChrome` (shared stage/scene/ESC/drag) | `tools/check_guardrails.py` §C |
| Logs never interpolate task names or full filesystem paths (a file's base name, via `File.getName()`/`Path.getFileName()`, is allowed; a task name's length is allowed) | `tools/check_guardrails.py` §D |
| Every public method of a production interface carries Javadoc (the Junior standard's one mechanized rule, §8) | `tools/check_guardrails.py` §E |
| Formatting (Google Java Format, AOSP) | `spotlessCheck` in the gauntlet; `spotlessApply` fixes |
| No compiler warnings: `-Xlint:all -Werror` (exclusions: `-processing`, `-this-escape`) | `build.gradle.kts` (`tasks.withType<JavaCompile>`) |
| Every path cited in `AGENTS.md`/`ABOUT.md` exists | `tools/check_manual_refs.py` (gauntlet step 2) |
| Schema census: exact tables/columns of schema v2; `user_version` = 2 | `persistence/src/test/java/com/marodriguezd/taskflow/persistence/DatabaseManagerTest.java` (`freshSchemaMatchesExactCensus`) |
| v1 → v2 upgrade is additive, lossless; single shared fixture | `DatabaseManagerTest` + `persistence/src/test/resources/schema-v1.sql` + `tools/upgrade_check.py` in CI |
| Exactly six UI languages (`en`, `es`, `de`, `fr`, `it`, `zh-Hans`); key parity across bundles | `ui/src/test/java/com/marodriguezd/taskflow/ui/i18n/LocaleFilesTest.java`, `ui/src/test/java/com/marodriguezd/taskflow/ui/i18n/MessagesBundleTest.java`, `ui/src/test/java/com/marodriguezd/taskflow/ui/i18n/LanguagesTest.java` |
| Release contract: strict `vMAJOR.MINOR.PATCH` tag = `build.gradle.kts` version = tagged commit; notes section 125–250 words; all three platform artifacts present | `tools/release_check.py` (`--strict`, validate + release jobs), `tools/extract_release_notes.py` |
| Packaged app actually works: resources, launch/exit, GUI/audio acceptance, data survives package removal | `tools/app_smoke_test.py`, `tools/acceptance_check.py`, `tools/data_preservation_check.py` (CI, after the gauntlet) |
| Branch protection: 1 approval + required CI checks on `main` | GitHub repository settings (outside the repo) |

## 4. Behavioral invariants (pinned by the suite)

- **Single active timer**, monotonic deadlines; expiry archives `COMPLETED` transactionally and zeroes the remaining time (task stays listed at 00:00) — `service/src/test/java/com/marodriguezd/taskflow/service/TimerServiceTest.java`, `app/src/test/java/com/marodriguezd/taskflow/EndToEndFlowTest.java`.
- **No persistence on the JavaFX thread**: `MainWindow` single-thread executor (`taskflow-ui-persistence`), in-order `Platform.runLater`, generation-guarded renders; `HistoryDialog` loads on `taskflow-history-load`; background failures are logged — `ui/src/test/java/com/marodriguezd/taskflow/ui/MainWindowAsyncUiTest.java`.
- **Editing stops the timer** and rescales remaining time proportionally (expired → full new duration); durations 1–999 min; names non-empty — `service/src/test/java/com/marodriguezd/taskflow/service/TaskServiceTest.java`.
- **History is move semantics**: complete/delete archive (`COMPLETED`/`DELETED`), restore creates a task and removes the history row — `TaskServiceTest.java`, `persistence/src/test/java/com/marodriguezd/taskflow/persistence/SqliteHistoryRepositoryTest.java`.
- **Sound fallback**: undecodable user `bell.mp3` → bundled `src/main/resources/assets/bell.wav`; the user file is never overwritten — `service/src/test/java/com/marodriguezd/taskflow/service/SoundServiceTest.java` + captured samples in `tools/acceptance_check.py`.
- **Startup safety nets**: pre-migration copy `taskflow.db.bak`; unopenable DB quarantined to `taskflow.db.corrupt-<timestamp>` (never deleted); newer schema rejected — `DatabaseManagerTest.java`.
- **Preferences persist** (theme, always-on-top, sound, language BCP 47, glass opacity 0.40–1.00, geometry); data dir per OS via `PlatformService` — `service/src/test/java/com/marodriguezd/taskflow/service/PlatformServiceTest.java`, `persistence/src/test/java/com/marodriguezd/taskflow/persistence/SqlitePreferenceRepositoryTest.java`.
- **Theme**: `ThemeManager` stacks `ui/src/main/resources/css/base.css` + `light.css`/`dark.css` on every registered scene, live. the main panel's glass gradient lives only in `MainWindow.applyGlassOpacity` (its alpha is the user's glass-opacity preference, which JavaFX CSS cannot parameterize; the themes' `.main-panel` rules carry the border only) and is built with `String.format` strings — literal `%` must be escaped as `%%` (the packaged smoke test catches violations at startup).

## 5. Commands

```bash
./gradlew gauntlet          # the gate (§1)
./gradlew spotlessApply     # fix formatting
./gradlew run               # run in development
./gradlew jpackageImage     # standalone app image (build/dist/TaskFlow)
./gradlew jpackagePackage   # native package for the current OS
python3 tools/check_guardrails.py   # guardrails alone
python3 tools/check_manual_refs.py  # manual citations alone
```

## 6. Discipline only (no machine checks these)

- **Never weaken, delete, or `@Disabled` a test to make CI pass.** Fix the code; if a test is genuinely wrong, say why and change it deliberately.
- **Never translate**: log messages, SQL, preference keys, enum names/codes, class/package names, exception messages. UI text lives only in `ui/src/main/resources/i18n/messages.properties` and its five locale siblings.
- **Schema changes stay additive** (the §3 census detects any change; choosing to only add is on you): never rename/drop columns; keep `CREATE TABLE IF NOT EXISTS` idempotent.
- **Never delete or rewrite the user's database or legacy files** as a side effect of refactoring.
- **Docs tell the truth**: `README.md` + translations, `ABOUT.md`, `RELEASE_NOTES.md` describe only what exists; update them in the same change when a contract they describe changes — this manual included.
- **Releases/tags are the owner's**: agents must not create, modify, delete, or retag them without an explicit owner request. Everything publishes as a **pre-release** until the owner has tested it (owner policy; since 2026-12-16 the owner's desktop tests on Linux are delegated to the agent, whose packaged-app pass counts as the test); published stable is 1.1.1 (promoted 2026-12-17 on the owner’s order after the delegated Linux render-verified pass on the packaged build), and the six READMEs advertise 1.1.1 as *Latest*. The old `1.2.x` line is history in `RELEASE_NOTES.md` — never recreate its tags.
- **License is GPL-3.0-only** (`LICENSE`; jar manifest `Implementation-License` in `app/build.gradle.kts`). Do not relicense.
- **Work focused**: no unrelated refactors, no drive-by reformatting, no new dependencies without need; keep generated output (`build/`, `.gradle/`, `dist/`, `out/`, `tools/__pycache__/`) out of commits; do not commit or push unless the user asks.
- **Visual correctness** of themes and dialogs is human-checked; machines only prove the app starts and behaves.
- **The Junior standard (§8)** beyond its one mechanized rule (interface Javadoc, §3): the rest of the bar — Javadoc across the whole public API, named sections and named methods, the told concurrency and exception policy, readable tests — is discipline only; a reviewer holds it, no machine pretends to.

## 7. The project's skill set

The set under `skills/` is part of this project, not an external extra
(provenance and pins in `skills/PROVENANCE.md`). It applies as continuous
practice:

- **Java core**: `java-development` — framework-free Java with Gradle,
  Spotless and jlink/jpackage packaging: this project's own toolchain.
- **Testing**: `java-junit` — JUnit 6 on Gradle 9, AssertJ/Mockito
  discipline, JaCoCo; its guardrails restate §6 (never weaken a failing
  test to make it pass).
- **Build**: `gradle-best-practices` (the audit catalog for the
  build scripts) and `gradle-wrapper-upgrade` for deliberate
  wrapper bumps.
- **Documentation**: `java-docs` (Javadoc that documents only what the
  code does), `changelog-automation` (the `RELEASE_NOTES.md` practice),
  `architecture-decision-records`, and `avoid-ai-writing` (the fleet's
  no-slop standard for the READMEs and release notes).
- **Process**: `code-review-excellence` and `git-advanced-workflows` —
  under this repo's own rules: where a skill and this manual disagree,
  this manual wins.

The JavaFX layer itself has no vendored skill: the one dedicated
collection is unlicensed (see `skills/PROVENANCE.md`). JavaFX work
follows this manual and the codebase's own patterns.

The set is updated by re-vendoring from upstream and bumping the pin in
`skills/PROVENANCE.md`; never edit a vendored skill in place. Local
adaptations belong in this AGENTS.md or in a project-owned skill under
a different name.

## 8. The Junior standard

TaskFlow is code its owner — a junior Java developer — can read, explain and
defend line by line. This is the bar the Junior passes (J1–J5, 2026-12-29)
left in the code, and the standard every later change is held to:

- **The public API is documented whole.** Every public type and member
  carries Javadoc that states what it does and why, not just what its name
  already says. For production interfaces the rule is mechanized
  (`tools/check_guardrails.py` §E, listed in §3); for the rest of the public
  API it is discipline only (§6).
- **Constructors and long methods read as an index**: named private sections,
  in construction order, one task each — a reader follows the names and opens
  a section's body only when its name is not enough.
- **Lambdas follow the same rule**: a one-line handler is ordinary JavaFX
  idiom and stays; a block lambda carrying real logic becomes a named method
  instead.
- **Concurrency and exceptions are told where they run**: the threading model
  (what each lock protects, which thread touches what, where the
  `Platform.runLater` hops happen) and the exception policy (what is thrown,
  what is caught, and why) live in comments at the code that executes them,
  not in a separate document that can drift.
- **Tests read themselves** (the light bar): names state the case and the
  expected outcome; a setup that is not obvious at a glance carries a short
  scenario comment.

Only the interface-Javadoc rule is mechanized; everything else in this
section is discipline only (§6).
