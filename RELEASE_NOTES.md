# TaskFlow v1.1.1 — Verdigris

TaskFlow 1.1.1 ships the header sound toggle that landed after 1.1.0 and re-tints both Liquid Glass themes to Verdigris, the house palette sampled from Project Mountain. Tasks, timers, history, and data behave exactly as before.

## Highlights

- **Sound toggle:** A speaker button in the header turns the timer completion chime on or off. The choice applies immediately, persists with your other preferences, and is labelled in all six languages.
- **Verdigris dark theme:** The dark theme now uses the palette sampled from Project Mountain's real interface — a deep slate background, soft green primary, mint secondary, and warm amber tertiary — replacing the former violet and blue accents. The primary button runs from light green to mint with dark green text, and selection, hover, and focus states follow the same family.
- **Verdigris light theme:** The light scheme follows the same family, derived from it until a light Verdigris render can be sampled. The frosted-glass mechanics, layout, and interactions are unchanged in both themes.
- **Corrections:** Two Italian strings were fixed: the decimal comma in the glass opacity readout and the history restore label.

---

# TaskFlow v1.1.0 — Liquid Glass Refresh

TaskFlow 1.1.0 refines the Liquid Glass interface and hardens the data layer underneath it, with no changes to how tasks, timers, or history behave day to day.

## Highlights

- **Refreshed Liquid Glass:** A new specular light layer, brighter glass borders, a unified corner-radius scale, and deeper, softer shadows across panels, cards, and dialogs on Windows, macOS, and Linux alike.
- **Complete interaction states:** Buttons, fields, sliders, and cards now cover hover, pressed, focused, and disabled states consistently; history cards respond to hover for the first time, and the countdown timer renders in a modern monospace stack.
- **Smoother interface:** Task operations, list rendering, and history loading run off the UI thread, so the window stays responsive even while the database is busy or locked.
- **Safer data:** An automatic backup before every schema migration, and quarantine recovery for unreadable databases, which are renamed — never deleted — so the data can be recovered by hand.
- **Under the hood:** One shared dialog chrome for every dialog, refreshed dependencies, and a pinned, checksum-verified AppImage build tool.

---

# TaskFlow v1.0.0 — Java 21 Desktop Task Manager

TaskFlow 1.0.0 is a cross-platform desktop task manager featuring Pomodoro timers, local SQLite storage, translucent Liquid Glass styling, and self-contained native bundles with Java 21 included.

## Highlights

- **Task Management & Pomodoro:** Prioritized tasks with countdown timers, visual progress bars, and the single-active-timer invariant. Timer listener notifications dispatch outside monitor locks to ensure zero UI thread contention.
- **Liquid Glass Interface:** Frameless desktop window with adjustable glass opacity, dark and light themes, and multi-monitor dialog positioning.
- **Optimized SQLite Persistence:** Local-only database with WAL mode, prepared statement reuse, atomic transaction batching, and idempotent history archival.
- **Internationalization (i18n):** Native interface across six languages (English, Spanish, German, French, Italian, Simplified Chinese) with instant runtime switching.
- **Audio Notification:** Customizable timer completion chime with synchronous audio probing and bundled PCM WAV fallback.
- **Native Packaging:** Bundled Java 21 installers for Windows, Linux, and macOS Apple Silicon.

## Native packages with bundled Java

Packages bundle Java 21, so a separate runtime installation is not required.

| Platform | Package | Notes |
| --- | --- | --- |
| Windows (x64) | `TaskFlow-1.0.0.msi` | MSI installer with Start Menu shortcut |
| Linux (x86_64) | `TaskFlow-1.0.0-x86_64.AppImage` | Portable AppImage with desktop integration |
| macOS (Apple Silicon) | `TaskFlow-1.0.0.dmg` | DMG disk image for ARM64 |

Verify downloads with `sha256sum -c checksums.txt`.

---

# TaskFlow v1.2.4 — Legacy Import & Sound Reliability Patch

TaskFlow 1.2.4 improves legacy-data import safety, time-zone-independent history matching, and completion-sound fallback. It also strengthens packaged-app checks and verifies user data survives package removal.

## Highlights

- **Transactional legacy provenance:** Records each processed source by SHA-256 and commits its ledger entry and imported rows together. Repeated imports are skipped while repeated records within one source retain their multiplicity.
- **Stable history identity:** Matches legacy history by canonical local timestamps across time-zone changes without rewriting stored event times. Pre-v2 rows retain unknown provenance; if an old source backup is restored, the first provenance-aware import can add a duplicate rather than risk suppressing a legitimate record.
- **Reliable completion audio:** Validates the user-configurable `bell.mp3` and falls back to bundled `bell.wav` when MP3 decoding fails. The application does not overwrite the user's custom sound.
- **Verified upgrades and removal:** Runs the packaged app against a populated v1 database, checks SQLite integrity and preserved records/preferences, and verifies that data survives AppImage deletion, copied-app removal, and MSI uninstall.

## Native packages with bundled Java

Packages bundle Java 21, so a separate Java installation is not required.

| Platform | Package |
| --- | --- |
| Windows (x64) | `TaskFlow-1.2.4.msi` |
| Linux (x86_64) | `TaskFlow-1.2.4-x86_64.AppImage` |
| macOS (Apple Silicon) | `TaskFlow-1.2.4.dmg` |

Verify downloads with `sha256sum -c checksums.txt`.

## Upgrading from 1.2.3

Install the new package over the previous version. The schema upgrade is additive, and automated checks verify that tasks, history, preferences, and user data are preserved.

---

# TaskFlow v1.2.3 — Liquid Glass Intensity & Dialog Legibility Patch

TaskFlow 1.2.3 adds an adjustable Liquid Glass intensity slider to fine-tune window translucency and makes modal dialog backgrounds 98% opaque, ensuring crisp text legibility over any desktop wallpaper.

## Highlights

- **Modal Dialog Legibility**: Increased modal dialog card background opacity to 98% in both Dark and Light themes. Text, copyright, and legal information remain sharp and perfectly readable even against complex, high-contrast desktop wallpapers.
- **Liquid Glass Opacity Slider**: Added an interactive opacity slider (40% to 100%, default 80%) in the "More information" dialog. Dragging the slider dynamically adjusts window translucency in real time.
- **Glass Opacity Persistence**: The selected opacity preference is saved to SQLite under the `glass_opacity` key and restored across application launches.
- **Full Localization**: The new opacity slider label is localized across all five supported languages (English, Spanish, German, Italian, and Simplified Chinese).

## Native packages with bundled Java

Installers are produced with `jpackage` and **bundle a full Java 21 runtime**, so end users do **not** need to install Java.

| Platform | Package | Notes |
| --- | --- | --- |
| Windows (x64) | `TaskFlow-1.2.3.msi` | MSI installer with Start Menu shortcut |
| Linux (x86_64) | `TaskFlow-1.2.3-x86_64.AppImage` | AppImage with bundled Java runtime; requires a compatible Linux userspace and desktop/runtime libraries; no FUSE required (falls back to `--appimage-extract-and-run`) |
| macOS (Apple Silicon) | `TaskFlow-1.2.3.dmg` | DMG image built on an ARM64 runner (not a universal binary) |

Verify your download before installing:

```bash
sha256sum -c checksums.txt
```

## Upgrading from 1.2.2

Just install the new package over the previous one — user data, SQLite database, tasks, preferences, and window geometry are preserved automatically.

---

# TaskFlow v1.2.2 — Light Theme Liquid Glass Transparency Patch

TaskFlow 1.2.2 brings the Apple Liquid Glass translucent material and ambient lighting to the Light theme, ensuring full transparency across both Dark and Light modes on all platforms.

## Highlights

- **Light Theme Liquid Glass**: Replaced opaque light theme background colors with translucent frosted glass materials (`rgba` layers with 78%–84% base opacity), specular refraction borders, and subtle pastel ambient lighting mesh orbs.
- **Translucent Light Components**: Updated task cards, history cards, modals, and header/footer bars in light theme to float translucently over desktop content.

## Native packages with bundled Java

Installers are produced with `jpackage` and **bundle a full Java 21 runtime**, so end users do **not** need to install Java.

| Platform | Package | Notes |
| --- | --- | --- |
| Windows (x64) | `TaskFlow-1.2.2.msi` | MSI installer with Start Menu shortcut |
| Linux (x86_64) | `TaskFlow-1.2.2-x86_64.AppImage` | AppImage with bundled Java runtime; requires a compatible Linux userspace and desktop/runtime libraries; no FUSE required (falls back to `--appimage-extract-and-run`) |
| macOS (Apple Silicon) | `TaskFlow-1.2.2.dmg` | DMG image built on an ARM64 runner (not a universal binary) |

Verify your download before installing:

```bash
sha256sum -c checksums.txt
```

## Upgrading from 1.2.1

Just install the new package over the previous one — user data, SQLite database, tasks, preferences, and window geometry are preserved automatically.

---

# TaskFlow v1.2.1 — Windows Transparency Patch

TaskFlow 1.2.1 brings true frameless window transparency to Windows, matching the Apple Liquid Glass rendering of Linux and macOS.

## Highlights

- **Windows Frameless Transparency**: Windows now renders in frameless `StageStyle.TRANSPARENT` mode, eliminating the opaque OS window frame and bringing the full Apple Liquid Glass translucent aesthetic, continuous rounded corners, and integrated draggable header to Windows users.

## Native packages with bundled Java

Installers are produced with `jpackage` and **bundle a full Java 21 runtime**, so end users do **not** need to install Java.

| Platform | Package | Notes |
| --- | --- | --- |
| Windows (x64) | `TaskFlow-1.2.1.msi` | MSI installer with Start Menu shortcut |
| Linux (x86_64) | `TaskFlow-1.2.1-x86_64.AppImage` | AppImage with bundled Java runtime; requires a compatible Linux userspace and desktop/runtime libraries; no FUSE required (falls back to `--appimage-extract-and-run`) |
| macOS (Apple Silicon) | `TaskFlow-1.2.1.dmg` | DMG image built on an ARM64 runner (not a universal binary) |

Verify your download before installing:

```bash
sha256sum -c checksums.txt
```

## Upgrading from 1.2.0

Just install the new package over the previous one — user data, SQLite database, tasks, preferences, and window geometry are preserved automatically.

---

# TaskFlow v1.2.0 — Apple Liquid Glass Design Release

TaskFlow 1.2.0 introduces the **Apple Liquid Glass** design language, bringing native window translucency, dynamic ambient mesh lighting, and continuous organic glass surfaces across the entire interface.

## Highlights

- **Native Window Translucency**: Frameless windows and modal dialogs render with true transparency (`StageStyle.TRANSPARENT`), eliminating rectangular corner artifacts and floating cleanly over the desktop.
- **Apple Liquid Glass Material**:
  - Translucent glass cards with 16px continuous rounded curvature, subtle specular refraction borders, and soft diffuse ambient shadows.
  - Dynamic ambient mesh backdrop featuring violet and cyan radial light orbs that gently show through translucent surfaces.
  - Action buttons redesigned with `.glassProminent` pill styling, top reflection highlights, and glowing hover states.
  - Frosted glass progress bars with translucent white tracks.
  - Refined modal dialogs (Add Task, Edit Task, History, About) with floating glass containers.
- **Theme Polish**: Dark and Light themes updated to align with the new continuous glass curvature and specular highlights.
- **Updated Visual Documentation**: Fresh high-resolution screenshots in the repository documentation reflecting the new Liquid Glass design.

## Native packages with bundled Java

Installers are produced with `jpackage` and **bundle a full Java 21 runtime**, so end users do **not** need to install Java.

| Platform | Package | Notes |
| --- | --- | --- |
| Windows (x64) | `TaskFlow-1.2.0.msi` | MSI installer with Start Menu shortcut |
| Linux (x86_64) | `TaskFlow-1.2.0-x86_64.AppImage` | AppImage with bundled Java runtime; requires a compatible Linux userspace and desktop/runtime libraries; no FUSE required (falls back to `--appimage-extract-and-run`) |
| macOS (Apple Silicon) | `TaskFlow-1.2.0.dmg` | DMG image built on an ARM64 runner (not a universal binary) |

Verify your download before installing:

```bash
sha256sum -c checksums.txt
```

## Upgrading from 1.1.3

Just install the new package over the previous one — your data is untouched. The database schema is unchanged, all tasks, history, preferences, theme, language, and window geometry carry over, and no migration step is required.

---

# TaskFlow v1.1.3 — Legal Information Patch

TaskFlow 1.1.3 is a maintenance patch focused on making the project's licensing information clearly visible inside the application.

## Changes

- Added a **More information** dialog accessible from the main window.
- The dialog identifies the project as **GNU General Public License v3.0 only (GPL-3.0-only)**.
- Added the copyright notice and explicit no-warranty notice.
- Added a button linking to the official GNU GPL v3.0 terms.
- Localized the legal information in all five supported application languages.

There are no new task-management features, database schema changes, or data migrations in this release.

# TaskFlow v1.1.2 — Dependency & Build Maintenance Release

TaskFlow 1.1.2 is a maintenance release with no application behavior changes: no new features, no database schema changes, and no data migration. It refreshes the dependency and build toolchain to current stable releases and stays on the Java 21 / JavaFX 21 LTS lines.

## Dependency and toolchain updates

- **Gradle** 8.10.2 → 9.8.0 (via wrapper)
- **JavaFX** 21.0.4 → 21.0.12 (latest in the JavaFX 21 LTS line matching JDK 21)
- **SQLite JDBC** 3.47.2.0 → 3.53.4.0
- **SLF4J** 2.0.16 → 2.0.20, **Logback** 1.5.16 → 1.6.5
- **Jackson** (`jackson-databind`, `jackson-datatype-jsr310`) 2.18.2 → 2.22.3
- **JUnit** 5.11.4 → 5.14.4 (with an explicit `junit-platform-launcher` 1.14.4), **AssertJ** 3.27.0 → 3.27.7
- **Spotless** 7.0.2 → 8.10.3 with **Google Java Format** 1.24.0 → 1.36.1 (AOSP style), **JaCoCo** 0.8.12 → 0.8.15
- **CI/release actions** refreshed to current major versions, all pinned to immutable SHAs
- **Build maintenance** — the `releaseStamp` provenance task now captures the project version at configuration time (Gradle 9 future-proofing; the build reports zero deprecation warnings), and `gradle.properties` carries the `--add-exports` JVM flags Google Java Format requires on JDK 16+

## Native packages with bundled Java

Installers are produced with `jpackage` and **bundle a full Java 21 runtime**, so end users do **not** need to install Java.

| Platform | Package | Notes |
| --- | --- | --- |
| Windows (x64) | `TaskFlow-1.1.2.msi` | MSI installer with Start Menu shortcut |
| Linux (x86_64) | `TaskFlow-1.1.2-x86_64.AppImage` | AppImage with bundled Java runtime; requires a compatible Linux userspace and desktop/runtime libraries; no FUSE required (falls back to `--appimage-extract-and-run`) |
| macOS (Apple Silicon) | `TaskFlow-1.1.2.dmg` | DMG image built on an ARM64 runner (not a universal binary) |

Verify your download before installing:

```bash
sha256sum -c checksums.txt
```

## Upgrading from 1.1.1

Just install the new package over the previous one — your data is untouched. This is a drop-in maintenance release: the database schema is unchanged, all tasks, history, preferences, theme, language, and window geometry carry over, and no migration step is required.

---

# TaskFlow v1.1.1 — Stability Patch Release

TaskFlow 1.1.1 was a patch release that fixed issues found during post-release testing of 1.1.0. It contained no new features: every change was a low-severity fix or documentation improvement, and existing data, preferences, and the database schema were untouched.

## Fixes

- **Clean application shutdown** — closing the window now goes through the standard JavaFX shutdown path, so `Application.stop()` always runs and the SQLite database is explicitly closed (with a WAL checkpoint) on every normal exit. Previously an immediate hard process exit could race past that cleanup.
- **Corrupt timestamps are logged** — malformed or unparseable `created_at`/`updated_at`/`event_at` values in the local database now produce a warning with the column, the raw value, and the parser error before falling back to the current time. Valid data is unaffected; previously the fallback was silent.
- **Locale-safe OS detection** — operating-system name checks now lowercase with `Locale.ROOT`, matching the rest of the codebase, so results cannot vary with the user's locale.
- **Documented audio limitation** — the code now documents a known JavaFX media behavior: on machines without an audio device, JavaFX may print a `MediaException` to stderr when the completion chime is played. It is cosmetic only; the application keeps running and timer completion, archiving, and persistence are unaffected.

## Native packages with bundled Java

Installers are produced with `jpackage` and **bundle a full Java 21 runtime**, so end users do **not** need to install Java.

| Platform | Package | Notes |
| --- | --- | --- |
| Windows (x64) | `TaskFlow-1.1.1.msi` | MSI installer with Start Menu shortcut |
| Linux (x86_64) | `TaskFlow-1.1.1-x86_64.AppImage` | AppImage with bundled Java runtime; requires a compatible Linux userspace and desktop/runtime libraries; no FUSE required (falls back to `--appimage-extract-and-run`) |
| macOS (Apple Silicon) | `TaskFlow-1.1.1.dmg` | DMG image built on an ARM64 runner (not a universal binary) |

Verify your download before installing:

```bash
sha256sum -c checksums.txt
```

## Supported platforms

- **Windows 10/11** (x64) — `.msi`
- **Linux** (x86_64; compatible userspace and desktop/runtime libraries required) — `.AppImage`
- **macOS (Apple Silicon)** — `.dmg`

Continuous integration builds, tests, and packages the application on all three platforms on every change.

## Upgrading from 1.1.0

Just install the new package over the previous one — your data is untouched. This is a drop-in patch: the database schema is unchanged, all tasks, history, preferences, theme, language, and window geometry carry over, and no migration step is required.

## Upgrading from the legacy (Python) version

If you used TaskFlow before the Java rewrite, the application detects your legacy JSON files on first launch and imports them into SQLite automatically:

- `taskflow_data.json` (tasks)
- `taskflow_history.json` (history)
- `taskflow_geometry.json` (window geometry)
- `taskflow_settings.json` (theme and window preferences)

Legacy files are looked up in the application data directory and in the home directory root (for example `~/.taskflow_data.json`). Every discovered location is imported, even when another location already populated the database. Because legacy records carry no stable identifiers, tasks and history are merged by content (name, priority, durations, and — for history — the event time), so already-present records are not duplicated while distinct records from every source are kept. Each processed file is renamed with a `.migrated` suffix, without overwriting an existing backup, so it is imported only once; the original contents are preserved as a backup. Migration failures are logged and never prevent the application from starting. Settings migration preserves any already-stored language and sound preferences.

## Data locations

| Platform | Data directory |
| --- | --- |
| Windows | `%APPDATA%\TaskFlow` |
| macOS | `~/Library/Application Support/TaskFlow` |
| Linux | `$XDG_DATA_HOME/TaskFlow`, falling back to `~/.TaskFlow` |

The directory contains the SQLite database (`taskflow.db`) and the notification sound (`bell.mp3`).

## Known limitations

- The interface ships in five languages only (English, Spanish, German, Italian, Simplified Chinese); French and Portuguese are not supported.
- On systems without an audio device the completion chime cannot play and JavaFX may print a media error to stderr; this does not affect application behavior.
- The Linux package ships as a portable `.AppImage`; there is no native `.deb`/`.rpm` repository integration (menu/shortcut registration depends on the desktop environment).
- The macOS package targets Apple Silicon; no Intel or universal build is provided.
- The Windows package is x64 only.

## License

TaskFlow v1.1.1 is released under the [GNU General Public License v3.0 only](LICENSE) (GPL-3.0-only).
