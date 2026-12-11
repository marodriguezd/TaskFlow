# AGENTS.md — TaskFlow

Authoritative project context for coding agents. Derived from the repository as it exists today; do not invent conventions that are not here.

## 1. Project overview

TaskFlow is a cross-platform desktop task manager with Pomodoro-style timers. The current implementation is **Java 21 + JavaFX**; there is no Python/PyQt6 application code left in the repository (only `tools/release_check.py`, CI tooling, remains Python). The legacy JSON → SQLite migration (`LegacyDataMigrator`) is retained solely for data compatibility with pre-2.0 installs.

User data is local-only: SQLite database plus a replaceable notification sound. No account, no cloud.

## 2. Technology stack

Verified dependencies/tools (from `build.gradle.kts`):

- Java 21 (Gradle toolchain), JavaFX 21.0.12 (OpenJFX Gradle plugin; controls, fxml, media, graphics)
- Gradle 9.9.3 via wrapper (`./gradlew`), Kotlin DSL (`build.gradle.kts`)
- SQLite via `org.xerial:sqlite-jdbc` (WAL mode)
- Jackson (`jackson-databind`, `jackson-datatype-jsr310`) — legacy JSON migration
- SLF4J + Logback (`src/main/resources/logback.xml`)
- JUnit 6 + AssertJ (tests)
- Spotless 8.12.0 with Google Java Format 1.36.1, **AOSP style** (4-space indent)
- `jpackage` (JDK 21) for native packaging
- `appimagetool` (SHA-256-pinned, fetched by `tools/build-appimage.sh` into `$HOME/.cache/taskflow/appimagetool` by default) for the Linux AppImage

## 3. Architecture

Package root `io.github.marodriguezd.taskflow` under `src/main/java`:

| Layer | Packages / classes | Responsibility |
| --- | --- | --- |
| Entry points | `TaskFlowApp` (JavaFX `Application`), `TaskFlowLauncher` (static `main`, required by jpackage), `SmokeTestSupport` | Composition root: wires repositories → services → UI, runs migration on startup, closes `DatabaseManager` on stop; `SmokeTestSupport` is the inert-by-default packaged-app smoke-test seam |
| Domain | `domain`: `Task`, `Priority`, `HistoryItem`, `HistoryEventType`, `ThemeMode`, `UserPreferences`, `WindowGeometry` | Pure records/enums, no framework or JDBC dependencies |
| Application services | `service`: `TaskService`, `TimerService`, `SoundService`, `PlatformService`, `ValidationException` | Business logic, timer coordination, validation, sound |
| Persistence | `persistence`: `DatabaseManager`, `TaskRepository`/`SqliteTaskRepository`, `TaskLifecycleRepository`, `HistoryRepository`/`SqliteHistoryRepository`, `PreferenceRepository`/`SqlitePreferenceRepository`, `LegacyImportRepository`/`SqliteLegacyImportRepository`, `LegacyRecordSignature`, `LegacyDataMigrator`, `PersistenceException` | Owns all SQLite access; repository interfaces are the only exposure; `TaskLifecycleRepository` groups atomic task/history transitions, while the legacy-import types persist source provenance and build canonical record signatures |
| UI | `ui`: `MainWindow`, `WindowGeometryResolver`, `ui.component` (`HeaderView`, `TaskCardView`, `ProgressBarView`, `EmptyStateView`, `Icons`), `ui.dialog` (`AddTaskDialog`, `EditTaskDialog`, `HistoryDialog`, `AboutDialog`, `DialogPositioning`, `DialogChrome`), `ui.i18n` (`Messages`, `LocaleManager`, `Languages`, `PriorityLabels`), `ui.theme` (`ThemeManager`, `UIConstants`) | JavaFX presentation only; `WindowGeometryResolver` clamps saved geometry to a safe monitor and `DialogPositioning` provides shared monitor-aware dialog placement |
| Utilities | `util`: `DateTimeUtil`, `TimeFormatter`, `LegacyTimestamp` | Formatting/parsing helpers; `LegacyTimestamp` preserves a legacy timestamp's canonical local value alongside its resolved instant |

**Dependency direction:** `ui` → `service` → `persistence`/`domain`; `persistence` → `domain`. Never reverse it:

- UI must not touch JDBC, `DatabaseManager`, or SQL — it goes through services and repository interfaces.
- Persistence stays behind repository interfaces; keep SQL inside the `Sqlite*` implementations.
- `domain` stays dependency-free and unit-testable.
- OS-specific behavior (data directories, default always-on-top, frameless window) lives only in `PlatformService`.

## 4. Behavioral invariants

Changes must preserve these (tests pin them: `TimerServiceTest`, `TaskServiceTest`, `EndToEndFlowTest`, `LegacyDataMigratorTest`, `PlatformServiceTest`):

- **Single active timer.** `TimerService.start()` autopauses any other running task (single-active-timer invariant). Only one countdown runs at any moment.
- Timer state uses absolute monotonic elapsed time; persistence writes run on a dedicated background executor. On expiry the task archives a `COMPLETED` history item transactionally and its remaining time is set to `0` (the task stays in the active list at 00:00).
- **UI threading:** user-initiated persistence never runs on the JavaFX thread. `MainWindow` queues task CRUD and list reloads on its own single-thread executor (`taskflow-ui-persistence`, separate from the timer's) and applies results via `Platform.runLater` in request order — a write and the repaint that reflects it travel in the same queued unit, and renders carry a generation so stale loads never paint over newer ones. `HistoryDialog` loads its rows the same way (`taskflow-history-load`). Failures in background UI work are logged, not swallowed.
- Editing a task stops its timer; remaining time scales proportionally to the new duration (an already-expired task resets to the full new duration). Duration is validated to 1–999 minutes; names must be non-empty (`ValidationException`).
- **History semantics:** manual completion → `COMPLETED` + `completed_manually=true`, task deleted; delete → `DELETED` archive (skipped when the task is already expired); restoring a history item creates a new task **and removes the history row** (move semantics). Completed/deleted tasks are archived, never silently lost.
- **Preferences persist:** theme (`DARK` default), always-on-top, sound-enabled, UI language, glass opacity, and window geometry (saved on move/resize/close, restored on start).
- **Language (i18n):** exactly six UI languages are supported — `en`, `es`, `de`, `fr`, `it`, `zh-Hans` (Portuguese is deliberately NOT supported; the set is pinned by `LocaleFilesTest`, which fails on any stray bundle file). The language is persisted as a locale-independent BCP 47 tag under the `language` preference key; blank = never chosen → first-run detection from the OS locale (unsupported OS locales, incl. `pt`, and Traditional Chinese → English). Runtime switching must update the live UI without restart (modals are closed during a switch). Translatable UI text lives only in `src/main/resources/i18n/messages*.properties`; the English base bundle is the deterministic fallback for missing keys. **Never translate:** log messages, SQL, preference keys, enum names/codes, package/class names, `ValidationException`/`PersistenceException` messages, or legacy-migrator data defaults (they become user data). `Priority` labels are localized only at render time (`ui.i18n.PriorityLabels`); parsing (`Priority.fromDisplayName`, English + legacy Spanish labels) and storage (`HIGH`/`MEDIUM`/`LOW` enum names) stay locale-independent.
- **Theme:** `ThemeManager` stacks `css/base.css` + `css/light.css`/`css/dark.css` over every registered `Scene`; switching must update all registered scenes live.
- **Legacy migration:** runs once at startup, non-fatal on any error (startup must never be blocked), and imports every discovered source even when the target tables already contain rows. Provenance is durable: `legacy_sources` records source kind + SHA-256 of the original bytes, and imported rows carry a source id and canonical content signature; the source record, rows, and provenance commit in one transaction, and the source is renamed to `*.migrated` (never overwriting an existing backup) only after that commit. Matching is a multiset over imported rows only — application-created rows (NULL provenance) never suppress a legacy record, repeated entries within one source keep their multiplicity, and deleted rows take their provenance with them. History identity uses the canonical **local** timestamp (`LegacyTimestamp`), so retries/restores under a different JVM time zone do not duplicate records or alter the stored `event_at`; `event_at` takes precedence over `completed_at`, and unparsable values use a documented fallback that is not a reliable identity. Geometry is applied home-root first then data-directory (data wins); settings are read only from the data directory; already-processed singleton sources are not re-applied. Pre-v2 rows keep unknown provenance (see §5); legacy Spanish priority labels (`alta`/`media`/`baja`) still parse via `Priority.fromDisplayName`.
- **Completion sound:** `SoundService` plays the user-replaceable `bell.mp3`. Before playback it probes the file synchronously with JavaFX `MediaPlayer`; when the host media backend cannot decode it (for example MP3 with an FFmpeg major newer than the bundled libav plugins), it plays the bundled `assets/bell.wav` fallback instead, so the completion still rings. The WAV fallback never replaces or overwrites the user file.
- **User data preservation:** never delete or rewrite the user's database or legacy files as a side effect of refactoring.
- **Log privacy:** logs record ids and metadata (such as a task name's length), never task names or absolute user paths.

## 5. Persistence

- **Database:** `taskflow.db` inside the per-user data directory resolved by `PlatformService`:
  - Windows `%APPDATA%\TaskFlow`, macOS `~/Library/Application Support/TaskFlow`, Linux `$XDG_DATA_HOME/TaskFlow` falling back to `~/.TaskFlow`; an existing legacy `~/.TaskFlow` directory wins for continuity.
  - The data directory also holds the user-replaceable `bell.mp3`; the application never rewrites it (the bundled `assets/bell.wav` fallback is extracted to a temporary file, not into the data directory).
- **Schema ownership:** only `DatabaseManager.initializeSchema()` creates schema — tables `tasks`, `history`, `preferences`, `legacy_sources` (+ indexes `idx_tasks_priority`, `idx_history_event_at`, `idx_tasks_legacy_signature`, `idx_history_legacy_signature`). SQLite `PRAGMA user_version` is explicitly versioned (current version 2). Version 1 → 2 is an additive, non-destructive upgrade: it creates `legacy_sources` and adds nullable provenance columns (`legacy_source_id`, `legacy_signature`, and history's `legacy_source_timestamp`) with idempotent column checks. Pre-existing rows keep `NULL` provenance and are never retroactively labelled as legacy-imported. Connections use `PRAGMA foreign_keys=ON`, WAL journal, `busy_timeout=3000`. `DatabaseManager.inMemory()` exists for tests.
- **Preference keys (introduced in 1.1.0):** `theme`, `always_on_top`, `sound_enabled`, `language` (BCP 47 tag; `""` = unset → first-run OS detection), `glass_opacity` (0.40–1.00, added in 1.2.3), `geo_x`/`geo_y`/`geo_width`/`geo_height`. Adding a key is additive-only — no schema change is needed for the key/value table. `LegacyDataMigrator.migrateSettingsFile` must preserve `language`/`sound_enabled` (it only overwrites `theme`/`always_on_top`).
- **Startup data safety nets:** before `DatabaseManager` applies a schema migration to an existing file database, it copies the file to `taskflow.db.bak` in the same directory (a timestamped name if that exists; never overwritten). The copy is best effort — a failed copy logs a warning and never blocks startup. If the database cannot be opened at all, `DatabaseManager.openWithRecovery` (used by `TaskFlowApp`) quarantines the file and its `-wal`/`-shm` sidecars by renaming them to `taskflow.db.corrupt-<timestamp>` (never deleted, never overwritten) and starts with a new empty database; the app logs an error and tells the user where the quarantined file is. A database with a newer-than-supported schema version is rejected, never quarantined.
- **Repositories** are the only read/write path: `SqliteTaskRepository`, `SqliteHistoryRepository`, `SqlitePreferenceRepository`.
- **Migration behavior:** `LegacyDataMigrator` imports legacy JSON from the data directory and home root (`~/.taskflow_data.json`, `~/.taskflow_history.json`, `~/.taskflow_geometry.json`), then renames each processed file with a `.migrated` suffix so it imports exactly once; contents are preserved as a backup.
- **Changing the schema safely:** keep `CREATE TABLE IF NOT EXISTS` idempotent for fresh installs; existing installs need an explicit, additive migration step (SQLite cannot alter columns in place) — handle new columns with defaults, add/adjust tests in `src/test/.../persistence/`, and never rename or drop existing columns. Schema changes are release-worthy behavior changes: update README/RELEASE_NOTES if user-visible.

## 6. Cross-platform behavior

Packaging targets actually produced by the pipeline:

| Platform | Artifact |
| --- | --- |
| Windows x64 | `TaskFlow-<version>.msi` |
| Linux x86_64 | `TaskFlow-<version>-x86_64.AppImage` (compatible Linux userspace and desktop/runtime libraries required) |
| macOS Apple Silicon | `TaskFlow-<version>.dmg` (built on ARM64 runners) |

- **Do not claim Intel or universal macOS builds.** Windows is x64 only.
- Runtime OS differences are isolated in `PlatformService` (data dirs, `getDefaultAlwaysOnTop()` = non-Windows, `usesFramelessWindow()` = true on every platform since the Liquid Glass panel) and in `build.gradle.kts` packaging flags (`--win-shortcut/--win-menu` on Windows, AppImage assembly on Linux). Keep new OS conditionals in those two places.

## 7. Build and development commands

```bash
./gradlew run              # run the app in development
./gradlew test             # test suite
./gradlew spotlessCheck    # verify formatting (fails CI on violations)
./gradlew spotlessApply    # apply formatting (run before committing)
./gradlew build            # compile + test + assemble
./gradlew jpackageImage    # standalone app image (build/dist/TaskFlow)
./gradlew jpackagePackage  # native package for the current OS (msi / dmg / AppImage)
python3 tools/acceptance_check.py       # Linux: packaged-app GUI/audio acceptance (private Xvfb + ALSA file PCM)
python3 tools/upgrade_check.py          # packaged app booted against a genuine v1 database
python3 tools/data_preservation_check.py prepare|verify --workdir <tmp>  # data survives package removal
```

Also present: `./gradlew releaseStamp` (writes `build/dist/RELEASE_VERSION`, normally run automatically) and `jpackageLinuxAppImage` (internal step of Linux packaging).

Note: Linux `jpackagePackage` needs `APPIMAGETOOL_SHA256` set (CI pins it in `release.yml`) or `APPIMAGETOOL_BIN` pointing to an existing `appimagetool` binary.

## 8. Testing rules

- After code changes, normally run at least `./gradlew spotlessCheck test`; use `./gradlew build` before declaring a change done. JaCoCo enforces at least 45% bundle line coverage in `check`/`build`. Persistence/timer/platform/packaging changes should also be verified with the specific tests below.
- Prefer deterministic tests: use `DatabaseManager.inMemory()` for persistence, no sleeps in timer tests (drive `TimerService` synchronously), no reliance on a display.
- **Never weaken, delete, or `@Disabled` a test just to make CI pass.** Fix the code; if a test is genuinely wrong, explain why and update it deliberately.
- When touching a area, update its tests in the same change:
  - persistence/schema → `SqliteTaskRepositoryTest`, `SqliteHistoryRepositoryTest`, `SqlitePreferenceRepositoryTest`, `LegacyDataMigratorTest`
  - timers/tasks/history → `TimerServiceTest`, `TaskServiceTest`, `EndToEndFlowTest` (history presentation mapping → `HistoryDialogTest`)
  - i18n/languages → `LanguagesTest`, `MessagesBundleTest`, `LocaleFilesTest`, `LocaleManagerTest`, `PriorityLabelsTest` (bundle parity/bijection, fallback, detection, switching)
  - platform paths/OS logic → `PlatformServiceTest`
  - domain/formatting → `domain/*Test`, `util/*Test`
  - sound → `SoundServiceTest` plus the captured-sample checks in `tools/acceptance_check.py` (enabled must write non-silent samples to the private ALSA file PCM, disabled must write none, corrupt/missing must stay stable and use the WAV fallback).
  - schema → keep `src/test/resources/schema-v1.sql` as the single v1 fixture shared by `DatabaseManagerTest` and `tools/upgrade_check.py`; never duplicate the legacy schema.
  - packaging → verify with `jpackageImage`/`jpackagePackage` locally and `python3 tools/app_smoke_test.py` (resource inventory + launch/exit); CI runs it on all three OSes. `python3 tools/upgrade_check.py` boots the packaged app against a v1 database and verifies the v2 upgrade + data preservation. `python3 tools/data_preservation_check.py` proves the database/bell/sentinel task survive MSI uninstall, deleting a copied `.app`, or deleting the AppImage. On Linux, `python3 tools/acceptance_check.py` drives the packaged app on a private Xvfb display with a disposable profile and a private ALSA file PCM (CRUD, timers, history, theme/language/geometry persistence, captured sound samples) without touching the real desktop or sound card. Physical audibility and visual review remain manual (acceptance checklist kept locally only: `docs/MANUAL_ACCEPTANCE.md`, gitignored and not part of the repository). The release validator is `tools/release_check.py` (has strict positive/negative behavior — keep it that way).

## 9. CI/CD and release rules

Workflows (`.github/workflows/`):

- **`ci.yml`** — push/PR to `main`/`master`. 3-OS matrix (Ubuntu/Windows/macOS), JDK **21** (Temurin), `--no-daemon`, runs `spotlessCheck`, `test`, `build`, `jpackageImage`, then `tools/app_smoke_test.py` (packaged resource inventory + launch/exit smoke using the `--smoke-test` seam; Xvfb on Linux), `tools/upgrade_check.py` (v1 → v2 through packaged startup), and `tools/acceptance_check.py`/`tools/data_preservation_check.py` on Linux. Linux builds the AppImage, smoke-tests it, and verifies its removal preserves data; macOS builds the DMG, smoke-tests a copied install, and verifies removing it preserves data; Windows builds/installs/smoke-tests the MSI, verifies uninstall preserves data, then removes the MSI. Uploads `taskflow-<os>-app-image` (path glob `build/dist/TaskFlow*` because macOS emits `TaskFlow.app`).
- **`release.yml`** — tag-driven: `push` of `v*` tags (plus `workflow_dispatch` with `validate_only`). Jobs: `validate` → `build` (3-OS matrix) → `release`.
  - Stable tags must be strict `vMAJOR.MINOR.PATCH` (no leading zeros); tag version, `build.gradle.kts` version, and built commit must all match — enforced by `tools/release_check.py --strict` in the validate job and again in the release job with `--artifacts-dir --require-platform-artifacts`.
  - Every platform package is accompanied in `build/dist` by a `RELEASE_VERSION` provenance stamp (written by `releaseStamp`); the validator compares it to the tag before publishing. The stamp is not part of the published downloadable artifacts.
  - **Only the `release` job has `contents: write`**; everything else is read-only.
  - Release assets are generated by the pipeline (never uploaded manually): `.msi`, `.AppImage`, `.dmg`, plus `checksums.txt` (SHA-256 of all three packages, also embedded in the release body).
  - **Release notes hygiene:** GitHub release bodies must contain ONLY the notes and highlights for that specific version plus checksums (extracted via `tools/extract_release_notes.py`). Never concatenate or accumulate previous versions' history into new release descriptions.
- **Agents must NOT create, modify, delete, or retag releases or tags unless the user explicitly requests it.**

## 10. Versioning

- `build.gradle.kts` `version = "..."` is the single source of the project version; the release tag must equal `v` + that value.
- **Current published stable version is `1.0.0`** (Java 21 baseline: Liquid Glass UI, six-language i18n, hardened persistence/concurrency, multi-monitor dialogs). Version `1.1.0` (Liquid Glass visual refresh, asynchronous UI persistence, data-safety hardening, shared dialog chrome) is the deliberate bump that supersedes it as the development target; it is first published as a GitHub pre-release, so the six READMEs keep advertising `1.0.0` as *Latest* until `1.1.0` is promoted to stable.
- The earlier `1.2.x`/`1.1.x` line (`1.2.4`, `1.2.3`, `1.2.2`, `1.2.1`, `1.2.0`, `1.1.3`, `1.1.2`, `1.1.1`, `1.1.0`) survives only as historical sections in `RELEASE_NOTES.md`. Those tags no longer exist on GitHub, were superseded by the `1.0.0` reset, and must not be recreated or treated as development targets.
- `RELEASE_NOTES.md` keeps one `# TaskFlow vX.Y.Z` section per release; only the section matching the pushed tag is published (`tools/extract_release_notes.py`), so new notes go on top and earlier sections are never concatenated into a release body.
- Published releases/tags must remain immutable — no deletion, retagging, or editing of a published release unless the project owner explicitly requests it (the v1.0.0 cleanup of 2026-10-18 was such an explicit request).
- Do not touch existing tags or the published release as part of unrelated work.

## 11. Packaging

- Packages are built with `jpackage` and **bundle a full Java 21 runtime** — end users do not need Java installed. Never claim otherwise.
- Packaging configuration lives in `build.gradle.kts` (`jpackageImage`, `jpackageLinuxAppImage`, `jpackagePackage`, `releaseStamp`), `tools/build-appimage.sh` (AppDir assembly + `appimagetool`), and the platform flags in `release.yml`. Repo-root `assets/` holds the icons passed to jpackage (`taskflow.ico`, `taskflow.icns`, `TaskFlow.png`).
- Do not casually replace the packaging mechanism (jpackage/AppImage) with another tool; it is validated end-to-end by the release pipeline.

## 12. Documentation

- `README.md` and `RELEASE_NOTES.md` must describe the actual implementation and the artifacts the pipeline actually publishes. Do not invent features, platforms, installers, or compatibility claims.
- When behavior/build/release contracts change, update the relevant doc section in the same change (README sections: Distribution, Releases, Data, Migration; release notes are regenerated per release by the pipeline).

## 13. Licensing

- License: **GNU General Public License v3.0 only (GPL-3.0-only)** — `LICENSE` full text; jar manifest carries `Implementation-License: GPL-3.0-only`.
- Do not replace or dual-license the project unless explicitly instructed by the project owner.

## 14. Agent workflow rules

1. Read the relevant files before modifying; derive changes from actual code, not assumptions.
2. Make focused changes. No unrelated refactors, no drive-by reformatting, no new dependencies without need.
3. Preserve the architecture in §3 unless there is a demonstrated reason to change it.
4. Run relevant tests (and `spotlessCheck`) after modifications; fix failures rather than bypassing them.
5. Update documentation when behavior, build, or release contracts change.
6. Never hide failures by weakening validation, tests, or release checks.
7. Keep generated/build output out of commits: `build/`, `.gradle/`, `dist/`, `out/`, `tools/__pycache__/`, IDE files are gitignored — never `git add -A` blindly.
8. Do not create/modify/delete releases or tags without an explicit user request (§9).
9. Do not commit unless the user asks; report state instead.

## 15. Definition of done

- [ ] Implementation complete and focused on the requested change
- [ ] `./gradlew spotlessCheck test` passes (`./gradlew build` for non-trivial changes)
- [ ] Relevant tests updated/added; no tests weakened
- [ ] Packaging verified when packaging/platform code changed (`jpackageImage`/`jpackagePackage`)
- [ ] README/RELEASE_NOTES updated if behavior, build, or release contracts changed
- [ ] No unrelated files changed; `git status` shows only the intended changes; no generated files staged
