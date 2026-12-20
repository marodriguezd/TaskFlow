# About TaskFlow

TaskFlow is a cross-platform desktop task manager with Pomodoro-style timers, built for
focused work without accounts or cloud. You create tasks with a duration, run one timer at a
time, and TaskFlow keeps a restorable history of everything you complete or delete. All data
stays on your machine, in a local SQLite database you can back up by copying a single folder.

- **Platforms:** Windows x64 (`.msi`), Linux x86_64 (`.AppImage`), macOS Apple Silicon (`.dmg`) — each package bundles a full Java 21 runtime; no Java installation required.
- **License:** GPL-3.0-only.
- **Status:** stable 1.0.0; 1.1.0 published as a pre-release (Liquid Glass visual refresh, asynchronous UI persistence, data-safety hardening).

## Features

- **Tasks with durations** (1–999 minutes), priorities (high/medium/low), and proportional rescaling of remaining time when a task is edited.
- **Single active timer:** starting one countdown autopauses any other; deadlines are computed from monotonic elapsed time, so system clock changes cannot corrupt a running timer.
- **History with move semantics:** completed and deleted tasks are archived (never silently lost) and can be restored; restoring removes the history entry.
- **Completion bell:** a user-replaceable `bell.mp3`, with a bundled WAV fallback when the host media backend cannot decode the MP3.
- **Liquid Glass interface:** frameless translucent window with adjustable glass opacity, light/dark themes that switch live across all windows.
- **Six UI languages:** English, Spanish, German, French, Italian, Simplified Chinese — detected from the OS on first run and switchable at runtime without restart.
- **Preferences that persist:** theme, always-on-top, sound on/off, language, glass opacity, and window geometry across restarts.
- **Data safety:** automatic backup copy before any schema migration, quarantine (never deletion) of an unopenable database, and an idempotent, provenance-tracked migration of pre-2.0 legacy JSON data.

## Architecture at a glance

Strict layers, one-way dependencies (`ui` → `service` → `persistence`/`domain`;
`persistence` → `domain`), enforced in CI by `tools/check_guardrails.py`:

| Layer | Responsibility |
| --- | --- |
| `domain` | Pure immutable records and enums (`Task`, `Priority`, `HistoryItem`, `UserPreferences`, …); no framework dependencies. |
| `service` | Business logic: task operations, timer coordination, sound, validation, platform resolution (`TaskService`, `TimerService`, `SoundService`, `PlatformService`). |
| `persistence` | All SQLite access behind repository interfaces (`TaskRepository`, `HistoryRepository`, `PreferenceRepository`, `TaskLifecycleRepository`); `DatabaseManager` owns the schema; `LegacyDataMigrator` imports pre-2.0 data with durable provenance. |
| `ui` | JavaFX presentation: `MainWindow`, task cards, dialogs (shared chrome in `ui.dialog.DialogChrome`), theming (`ui.theme.ThemeManager`), i18n (`ui.i18n`). |
| `util` | Time formatting/parsing helpers, including `LegacyTimestamp` for legacy-data identity. |

Key contracts:

- Repositories are the only read/write path to the database; the UI never touches JDBC.
- User-initiated persistence never runs on the JavaFX thread (dedicated executors, results applied in request order).
- Timer listeners are invoked outside the timer's monitor lock.
- The schema is versioned (`PRAGMA user_version` = 2) and evolves additively only.

## Technology

Java 21 + JavaFX 21, Gradle (Kotlin DSL), SQLite via JDBC, Jackson (legacy migration only),
SLF4J/Logback, JUnit 6 + AssertJ with a JaCoCo coverage gate, Spotless (Google Java Format),
and `jpackage` for native packaging. Verification is end-to-end in GitHub Actions: unit tests,
packaged-app smoke tests, a v1 → v2 upgrade check, GUI/audio acceptance on Linux, and
data-preservation checks on all three operating systems.

## Data and privacy

Local-only by design: no accounts, no telemetry, no network calls. Data lives in the per-user
directory resolved by `PlatformService` (Windows `%APPDATA%\TaskFlow`, macOS
`~/Library/Application Support/TaskFlow`, Linux `$XDG_DATA_HOME/TaskFlow` or `~/.TaskFlow`)
and contains `taskflow.db` plus the replaceable `bell.mp3`. Logs record ids and metadata,
never task names or absolute user paths.

## Repository map

- Layer modules — `util/`, `domain/`, `persistence/`, `service/`, `ui/` — each with its code under `<module>/src/main/java/com/marodriguezd/taskflow/<layer>/` and its tests beside it; `app/` wires them together (entry point, `app/src/main/resources/logback.xml`, packaging icons in `app/assets/`).
- `ui/src/main/resources/` — i18n bundles (`ui/src/main/resources/i18n/`) and themes (`ui/src/main/resources/css/`); `service/src/main/resources/assets/` — the bundled bell sounds.
- `persistence/src/test/resources/schema-v1.sql` — the shared v1 fixture for the upgrade tests.
- `tools/` — Python verification tooling used by CI (smoke, upgrade, acceptance, data preservation, release validation, layering).
- `.github/workflows/` — `ci.yml` (build & test matrix) and `release.yml` (tag-driven releases).
- `docs/` — README screenshots and architecture decision records (`docs/adr/`).
- [`AGENTS.md`](AGENTS.md) — the contributor/agent manual, with every rule tied to its enforcement.
