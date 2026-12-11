# AGENTS.md — TaskFlow

Manual for coding agents, rewritten 2026-12-11 from the code as it exists today.
Every rule states how it is enforced:

- **Guardrail:** the machine that fails when the rule breaks (test, lint, CI step, validator), with its exact path.
- **Discipline only:** no machine checks it today. These are marked honestly; do not pretend otherwise.

Product description lives in [`ABOUT.md`](ABOUT.md); user docs in [`README.md`](README.md);
per-version notes in [`RELEASE_NOTES.md`](RELEASE_NOTES.md).

## 1. What TaskFlow is

Cross-platform desktop task manager with Pomodoro-style timers: Java 21 + JavaFX, local-only
SQLite data, native packages via `jpackage`. No accounts, no cloud, no network features.

## 2. Stack (single source: `build.gradle.kts`)

| Component | Version | Pinned in |
| --- | --- | --- |
| Java / JavaFX | 21 / 21.0.12 | toolchain + OpenJFX plugin in `build.gradle.kts` |
| Gradle | 9.9.3 | `gradle/wrapper/gradle-wrapper.properties` |
| SQLite | `org.xerial:sqlite-jdbc` (WAL) | `build.gradle.kts` dependencies |
| Jackson | `jackson-databind` + `jackson-datatype-jsr310` (legacy JSON migration only) | `build.gradle.kts` |
| Logging | SLF4J + Logback | `src/main/resources/logback.xml` |
| Tests | JUnit 6 + AssertJ; JaCoCo gate ≥ 45 % bundle line coverage | `build.gradle.kts` (`jacocoTestCoverageVerification`) |
| Formatting | Spotless 8.12.0, Google Java Format 1.36.1, AOSP style | `build.gradle.kts` (`spotless {}`) |
| Packaging | `jpackage` (JDK 21); AppImage via `appimagetool` SHA-256-pinned | `build.gradle.kts`, `tools/build-appimage.sh`, `release.yml` env |

## 3. Architecture and layering

Package root `io.github.marodriguezd.taskflow` under `src/main/java/io/github/marodriguezd/taskflow/`:

| Layer | Contents | May depend on |
| --- | --- | --- |
| Entry | `TaskFlowApp`, `TaskFlowLauncher`, `SmokeTestSupport` | everything (composition root) |
| `domain` | records/enums: `Task`, `Priority`, `HistoryItem`, `HistoryEventType`, `ThemeMode`, `UserPreferences`, `WindowGeometry` | `java.*`, `util` only |
| `util` | `DateTimeUtil`, `TimeFormatter`, `LegacyTimestamp` | `java.*` only |
| `service` | `TaskService`, `TimerService`, `SoundService`, `PlatformService`, `ValidationException` | `domain`, `util`, repository interfaces |
| `persistence` | `DatabaseManager`, repository interfaces + `Sqlite*` implementations, `LegacyDataMigrator`, `PersistenceException` | `domain`, `util`, JDBC |
| `ui` (+ `ui.component`, `ui.dialog`, `ui.i18n`, `ui.theme`) | `MainWindow`, views, dialogs, `ThemeManager`, `LocaleManager` | `service`, `domain`, repository interfaces |

Rules:

- **Direction is one-way:** `ui` → `service` → `persistence`/`domain`; `persistence` → `domain`. Never reverse it. **Guardrail:** `tools/check_layering.py` (CI step “Verify layering rules (AGENTS.md architecture)” in `.github/workflows/ci.yml`; run it locally before pushing).
- **SQL lives only in `Sqlite*` implementations**; everything else uses the repository interfaces. `ui` never references `DatabaseManager`, `Sqlite*` or `java.sql`. **Guardrail:** `tools/check_layering.py`.
- **`domain` and `util` stay framework-free** (no JavaFX, JDBC, Jackson, SLF4J). **Guardrail:** `tools/check_layering.py`.
- **`javafx` in `service` is limited to `SoundService`** (media playback seam). **Guardrail:** `tools/check_layering.py`.
- **OS-specific behavior lives only in `PlatformService`** (and packaging flags in `build.gradle.kts`). **Guardrail:** `src/test/java/.../service/PlatformServiceTest.java` for the paths/defaults; new OS conditionals elsewhere are **discipline only**.
- Dialogs share stage/scene/ESC/drag setup via `ui.dialog.DialogChrome`; placement via `ui.dialog.DialogPositioning`. **Guardrail:** `ui/dialog/DialogPositioningTest.java`, `ui/dialog/AboutDialogTest.java`; using `DialogChrome` in a new dialog is **discipline only**.

## 4. Behavioral invariants

- **Single active timer:** `TimerService.start()` autopauses any other running task; deadlines use absolute monotonic elapsed time; on expiry the task archives a `COMPLETED` history item transactionally and its remaining time becomes `0` (it stays in the active list at 00:00). **Guardrail:** `service/TimerServiceTest.java`, `service/TaskServiceTest.java`, `EndToEndFlowTest.java`.
- **No persistence on the JavaFX thread:** `MainWindow` queues CRUD/reloads on its single-thread executor (`taskflow-ui-persistence`), applies results via `Platform.runLater` in request order, and generation-guards renders; `HistoryDialog` loads on `taskflow-history-load`. Background failures are logged, not swallowed. **Guardrail:** `ui/MainWindowAsyncUiTest.java`, `ui/MainWindowTest.java`, `ui/dialog/HistoryDialogTest.java`.
- **Editing a task stops its timer** and rescales remaining time proportionally (an expired task resets to the full new duration). Durations validate to 1–999 minutes; names must be non-empty (`ValidationException`). **Guardrail:** `service/TaskServiceTest.java`.
- **History is move semantics:** manual completion → `COMPLETED` + `completed_manually=true`, task deleted; delete → `DELETED` archive (skipped if already expired); restore creates a new task **and removes the history row**. Nothing is silently lost. **Guardrail:** `service/TaskServiceTest.java`, `persistence/SqliteHistoryRepositoryTest.java`, `EndToEndFlowTest.java`.
- **Completion sound:** `SoundService` probes the user `bell.mp3` with JavaFX `MediaPlayer`; if the host backend cannot decode it, it plays the bundled `assets/bell.wav` fallback and never overwrites the user file. **Guardrail:** `service/SoundServiceTest.java`; captured-sample proof in CI: `tools/acceptance_check.py` (step “Automated packaged-app acceptance (Linux)”).
- **Log privacy:** logs record ids and metadata (e.g. a task name's length), never task names or absolute user paths. **Discipline only** — no machine checks log statements today.

## 5. Persistence and data safety

- **Schema is owned only by `DatabaseManager.initializeSchema()`** — tables `tasks`, `history`, `preferences`, `legacy_sources`; `PRAGMA user_version` = 2; connections use `foreign_keys=ON`, WAL, `busy_timeout=3000`. v1 → v2 is additive and non-destructive (new table + nullable provenance columns, idempotent checks); pre-v2 rows keep `NULL` provenance. **Guardrail:** `persistence/DatabaseManagerTest.java` over the single shared fixture `src/test/resources/schema-v1.sql`; packaged proof in CI: `tools/upgrade_check.py` (all three OSes).
- **Schema changes** must stay additive: never rename/drop columns, keep `CREATE TABLE IF NOT EXISTS` idempotent, add tests under `src/test/java/.../persistence/` in the same change. **Guardrail:** the persistence test suite; the additivity itself is **discipline only**.
- **Data directory** comes from `PlatformService`: Windows `%APPDATA%\TaskFlow`; macOS `~/Library/Application Support/TaskFlow`; Linux `$XDG_DATA_HOME/TaskFlow` else `~/.TaskFlow` (an existing legacy `~/.TaskFlow` wins). It holds `taskflow.db` and the user-replaceable `bell.mp3`, which the app never rewrites. **Guardrail:** `service/PlatformServiceTest.java`.
- **Preference keys** (key/value table, additive-only): `theme`, `always_on_top`, `sound_enabled`, `language` (BCP 47; `""` = unset → first-run OS detection), `glass_opacity` (0.40–1.00), `geo_x`/`geo_y`/`geo_width`/`geo_height`. **Guardrail:** `persistence/SqlitePreferenceRepositoryTest.java`, `domain/UserPreferencesTest.java`.
- **Startup safety nets:** before migrating an existing file database, `DatabaseManager` copies it to `taskflow.db.bak` (timestamped if taken; never overwritten; best effort, never blocks startup). An unopenable database is quarantined by `openWithRecovery` to `taskflow.db.corrupt-<timestamp>` with its `-wal`/`-shm` sidecars (never deleted) and the app starts empty and tells the user; a newer-than-supported schema is rejected, never quarantined. **Guardrail:** `persistence/DatabaseManagerTest.java`.
- **Legacy migration** (`LegacyDataMigrator`) runs once at startup, is non-fatal on any error, and imports every discovered source even into non-empty tables. Provenance is durable: `legacy_sources` stores kind + SHA-256 of the original bytes; source record, rows and provenance commit in one transaction; the source is renamed to `*.migrated` (never overwriting a backup) only after that commit. Matching is a multiset over imported rows only — app-created rows (NULL provenance) never suppress a legacy record; history identity uses the canonical local timestamp (`util.LegacyTimestamp`); `event_at` beats `completed_at`. Settings are read only from the data directory and `migrateSettingsFile` preserves `language`/`sound_enabled`. **Guardrail:** `persistence/LegacyDataMigratorTest.java`, `tools/upgrade_check.py` in CI.
- **Never delete or rewrite the user's database or legacy files as a side effect of refactoring.** **Guardrail (packaged):** `tools/data_preservation_check.py` in CI proves database/bell/sentinel task survive package removal on all three OSes; in code changes, **discipline only**.

## 6. Internationalization

- **Exactly six UI languages:** `en`, `es`, `de`, `fr`, `it`, `zh-Hans` — Portuguese is deliberately not supported. Bundles: `src/main/resources/i18n/messages*.properties` (base + 5 locales); the English base bundle is the fallback for missing keys. **Guardrail:** `ui/i18n/LocaleFilesTest.java` (fails on any stray or missing bundle file), `ui/i18n/MessagesBundleTest.java` (key parity), `ui/i18n/LanguagesTest.java`.
- Language persists as a BCP 47 tag; first run detects from the OS locale (unsupported locales, incl. `pt` and Traditional Chinese, → English); runtime switching updates the live UI without restart and closes open modals. **Guardrail:** `ui/i18n/LocaleManagerTest.java`.
- **Never translate:** log messages, SQL, preference keys, enum names/codes, class/package names, exception messages, legacy-migrator data defaults. `Priority` is stored as enum names and localized only at render time (`ui.i18n.PriorityLabels`); parsing stays English + legacy Spanish labels. **Guardrail:** `ui/i18n/PriorityLabelsTest.java`, `domain/PriorityTest.java`; the never-translate list itself is **discipline only**.

## 7. Theming

- `ThemeManager` stacks `src/main/resources/css/base.css` + `light.css`/`dark.css` over every registered `Scene`; switching updates all registered scenes live. `MainWindow.applyGlassOpacity` mirrors the panel gradient in inline `String.format` styles — **every literal `%` there must be escaped as `%%`**, and gradient changes must update the CSS and both inline strings together. **Guardrail:** the packaged smoke test in CI (`tools/app_smoke_test.py`, launch of the real app on all three OSes) catches startup crashes from malformed format strings; visual correctness is **discipline only**.

## 8. Platform and packaging facts

- Pipeline artifacts, and only these: Windows x64 `TaskFlow-<version>.msi`; Linux x86_64 `TaskFlow-<version>-x86_64.AppImage`; macOS Apple Silicon `TaskFlow-<version>.dmg`. **Do not claim Intel/universal macOS or 32-bit Windows builds.** Packages bundle a full Java 21 runtime — users never need Java installed. **Guardrail:** `.github/workflows/release.yml` matrix + `tools/release_check.py --require-platform-artifacts`.
- Packaging configuration lives in `build.gradle.kts` (`jpackageImage`, `jpackageLinuxAppImage`, `jpackagePackage`, `releaseStamp`), `tools/build-appimage.sh`, and `release.yml`; icons come from repo-root `assets/`. Do not replace the `jpackage`/AppImage mechanism casually. **Discipline only.**

## 9. Commands

```bash
python3 tools/check_layering.py   # architecture guardrail (also a CI step)
./gradlew spotlessCheck           # formatting gate (spotlessApply fixes)
./gradlew test                    # suite + JaCoCo gate runs under `check`/`build`
./gradlew build                   # compile + test + assemble — required before declaring done
./gradlew run                     # run in development
./gradlew jpackageImage           # standalone app image (build/dist/TaskFlow)
./gradlew jpackagePackage         # native package for the current OS
python3 tools/app_smoke_test.py --image <image> --mode all   # packaged resource inventory + launch/exit
python3 tools/upgrade_check.py --image <image>               # packaged app vs a genuine v1 database
python3 tools/acceptance_check.py --image <image>            # Linux GUI/audio acceptance (private Xvfb + ALSA)
```

Linux `jpackagePackage` needs `APPIMAGETOOL_SHA256` (CI pins it in `release.yml`) or `APPIMAGETOOL_BIN`.

## 10. Testing rules

- The gate after any code change: `./gradlew spotlessCheck test`; `./gradlew build` before declaring done. **Guardrail:** CI (`.github/workflows/ci.yml`) runs Spotless, the suite, the JaCoCo ≥ 45 % verification, `build`, `jpackageImage`, and the packaged checks on Ubuntu/Windows/macOS — a red CI blocks merge (branch protection: 1 approval + required checks).
- **Never weaken, delete, or `@Disabled` a test to make CI pass.** Fix the code; if a test is genuinely wrong, say why and change it deliberately. **Discipline only** (it is the owner's rule, not a machine's).
- Deterministic tests: `DatabaseManager.inMemory()` for persistence, no sleeps in timer tests (drive `TimerService` synchronously), no display required. **Guardrail:** the suite runs headless in CI; flakiness shows up there, so treat it as a defect.
- Touch an area, update its tests in the same change — mapping: persistence → `persistence/*Test`; timers/tasks/history → `service/TimerServiceTest.java`, `service/TaskServiceTest.java`, `EndToEndFlowTest.java`; async UI → `ui/MainWindowAsyncUiTest.java`; dialogs → `ui/dialog/*Test`; i18n → `ui/i18n/*Test`; platform → `service/PlatformServiceTest.java`; sound → `service/SoundServiceTest.java` + `tools/acceptance_check.py`.
- `src/test/resources/schema-v1.sql` is the single v1 fixture, shared by `DatabaseManagerTest` and `tools/upgrade_check.py`; never duplicate the legacy schema. **Discipline only.**

## 11. CI/CD and releases

- **`ci.yml`** (push/PR to `main`/`master`): layering check → Spotless → tests + coverage → build → `jpackageImage` → packaged smoke/upgrade/acceptance/data-preservation per OS (see the workflow for the exact per-OS steps).
- **`release.yml`** (tag `v*`, or `workflow_dispatch` with `validate_only`): `validate` → `build` (3 OSes) → `release`. Tags must be strict `vMAJOR.MINOR.PATCH` matching `build.gradle.kts` version and the tagged commit; every package carries a `RELEASE_VERSION` stamp (`releaseStamp`) the validator compares to the tag. **Guardrail:** `tools/release_check.py --strict` in both the validate and release jobs (the latter with `--artifacts-dir --require-platform-artifacts`).
- Only the `release` job has `contents: write`. Release assets are pipeline-generated only (`.msi`, `.AppImage`, `.dmg`, `checksums.txt`); release bodies contain only that version's section of `RELEASE_NOTES.md` plus checksums. **Guardrail:** `tools/extract_release_notes.py` + `tools/release_check.py` (125–250-word section, strict tag format).
- **Agents must NOT create, modify, delete, or retag releases or tags unless the project owner explicitly requests it.** **Discipline only** — owner rule, enforced by the owner.

## 12. Versioning

- `build.gradle.kts` `version` is the single source; the release tag must equal `v` + that value. **Guardrail:** `tools/release_check.py --strict`.
- Current state: published stable is **1.0.0**; **1.1.0** is the development target and was published as a GitHub **pre-release** — the six READMEs keep advertising 1.0.0 as *Latest* until the owner promotes 1.1.0. All releases stay pre-release until the owner has tested them (owner policy).
- The old `1.2.x`/`1.1.x` line survives only as historical sections in `RELEASE_NOTES.md`; its tags no longer exist and must not be recreated. Published releases/tags are immutable without an explicit owner request.

## 13. Documentation duties

- `README.md` (and its five translations), `ABOUT.md`, and `RELEASE_NOTES.md` must describe the implementation and artifacts that actually exist — no invented features, platforms, or compatibility claims. **Discipline only.**
- When behavior, build, or release contracts change, update the affected doc in the same change. This manual included: if a rule here stops matching the code, fix the manual in the same PR. **Discipline only.**

## 14. License

GPL-3.0-only (`LICENSE`); the jar manifest carries `Implementation-License: GPL-3.0-only` (set in `build.gradle.kts`). Do not relicense or dual-license without the owner's explicit instruction. **Discipline only.**

## 15. Agent workflow

1. Read before modifying; derive changes from the actual code, not from this manual alone.
2. Focused changes only: no unrelated refactors, no drive-by reformatting, no new dependencies without need.
3. Run the §9 gate after modifications; fix failures instead of bypassing them.
4. Keep generated output out of commits (`build/`, `.gradle/`, `dist/`, `out/`, `tools/__pycache__/`, IDE files are gitignored) — never `git add -A` blindly.
5. Do not commit or push unless the user asks; never touch releases/tags without an explicit request (§11).

## 16. Definition of done

- [ ] Change complete and focused; layering check passes (`tools/check_layering.py`)
- [ ] `./gradlew spotlessCheck test` green (`./gradlew build` for non-trivial changes)
- [ ] Tests updated/added for the touched area; none weakened
- [ ] Packaging verified when packaging/platform code changed (`jpackageImage`/`jpackagePackage` + smoke)
- [ ] README / ABOUT / RELEASE_NOTES / this manual updated if a contract they describe changed
- [ ] `git status` shows only the intended changes; no generated files staged
