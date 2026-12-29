package com.marodriguezd.taskflow.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service managing operating system detection and platform-specific behavior (per-user data
 * directories, window styling conventions, defaults).
 */
public class PlatformService {

    private static final Logger log = LoggerFactory.getLogger(PlatformService.class);

    /** Operating systems the application knows how to place its data directory on. */
    public enum OS {
        WINDOWS,
        LINUX,
        MACOS,
        OTHER
    }

    private final OS currentOs;
    private final Path dataDirectory;
    private final Path legacyDirectory;

    /**
     * Creates the service for the machine it runs on, detecting the operating system and making
     * sure the per-user data directory exists.
     */
    public PlatformService() {
        this(
                detectOs(),
                Paths.get(System.getProperty("user.home", "."), ".TaskFlow"),
                System::getenv,
                System.getProperty("user.home"),
                true);
        log.info("Initialized PlatformService. OS: {}", currentOs);
    }

    /** Test seam: explicit OS, legacy directory, environment lookup, and user home. */
    PlatformService(
            OS os,
            Path legacyDirectory,
            Function<String, String> envLookup,
            String userHome,
            boolean ensureDirectory) {
        this.currentOs = os != null ? os : detectOs();
        this.legacyDirectory =
                legacyDirectory != null
                        ? legacyDirectory
                        : Paths.get(
                                (userHome != null && !userHome.isBlank())
                                        ? userHome
                                        : System.getProperty("user.home", "."),
                                ".TaskFlow");
        this.dataDirectory =
                resolveDataDirectory(this.currentOs, this.legacyDirectory, envLookup, userHome);
        if (ensureDirectory) {
            ensureDirectoryExists(this.dataDirectory);
        }
    }

    /**
     * Tells whether the detected operating system is Windows.
     *
     * @return {@code true} on Windows
     */
    public boolean isWindows() {
        return currentOs == OS.WINDOWS;
    }

    /**
     * Returns the default for the always-on-top window preference on this platform.
     *
     * @return {@code true} except on Windows, where windows follow the standard stacking rules
     */
    public boolean getDefaultAlwaysOnTop() {
        // Windows defaults to standard windowing; Linux/Wayland defaults to pinned/floating panel
        return !isWindows();
    }

    /**
     * Returns the per-user directory that holds all application data.
     *
     * @return the data directory; created at construction time when possible
     */
    public Path getDataDirectory() {
        return dataDirectory;
    }

    /**
     * Returns the path of the SQLite database file inside the data directory.
     *
     * @return path of {@code taskflow.db}
     */
    public Path getDatabasePath() {
        return dataDirectory.resolve("taskflow.db");
    }

    /**
     * Returns the path of the completion sound file inside the data directory.
     *
     * <p>Users can replace this file with a sound of their own; the bundled default is copied there
     * on first run.
     *
     * @return path of {@code bell.mp3}
     */
    public Path getUserSoundPath() {
        return dataDirectory.resolve("bell.mp3");
    }

    static OS detectOs() {
        return detectOs(System.getProperty("os.name", ""));
    }

    static OS detectOs(String osName) {
        String normalized = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        if (normalized.contains("mac") || normalized.contains("darwin")) {
            return OS.MACOS;
        } else if (normalized.contains("win")) {
            return OS.WINDOWS;
        } else if (normalized.contains("nix")
                || normalized.contains("nux")
                || normalized.contains("aix")) {
            return OS.LINUX;
        }
        return OS.OTHER;
    }

    static Path resolveDataDirectory(
            OS os, Path legacyDirectory, Function<String, String> envLookup, String userHome) {
        // If legacy ~/.TaskFlow already exists, prioritize keeping data in the established location
        if (legacyDirectory != null
                && Files.exists(legacyDirectory)
                && Files.isDirectory(legacyDirectory)) {
            return legacyDirectory;
        }

        String safeHome =
                (userHome != null && !userHome.isBlank())
                        ? userHome
                        : System.getProperty("user.home", ".");
        return switch (os) {
            case WINDOWS -> {
                String appData = envLookup != null ? envLookup.apply("APPDATA") : null;
                Path validAppData = validateAndNormalizeDataHome(appData);
                yield (validAppData != null)
                        ? validAppData.resolve("TaskFlow")
                        : Paths.get(safeHome, ".TaskFlow");
            }
            case MACOS -> Paths.get(safeHome, "Library", "Application Support", "TaskFlow");
            case LINUX -> {
                String xdgData = envLookup != null ? envLookup.apply("XDG_DATA_HOME") : null;
                Path validXdgData = validateAndNormalizeDataHome(xdgData);
                yield (validXdgData != null)
                        ? validXdgData.resolve("TaskFlow")
                        : Paths.get(safeHome, ".TaskFlow");
            }
            case OTHER -> Paths.get(safeHome, ".TaskFlow");
        };
    }

    /**
     * Validates that an environment variable directory path is non-blank, absolute, and normalized.
     * If relative or invalid, logs a warning and returns {@code null} to trigger fallback to
     * ~/.TaskFlow per the XDG Base Directory specification.
     */
    static Path validateAndNormalizeDataHome(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            return null;
        }
        try {
            Path path = Paths.get(rawPath);
            if (!path.isAbsolute()) {
                log.warn("Ignored non-absolute environment directory path");
                return null;
            }
            return path.normalize();
        } catch (Exception e) {
            log.warn("Ignored invalid environment directory path", e);
            return null;
        }
    }

    private void ensureDirectoryExists(Path dir) {
        try {
            if (dir != null) {
                if (!Files.exists(dir)) {
                    Files.createDirectories(dir);
                }
                if (Files.isDirectory(dir)) {
                    restrictPosixDirectoryPermissions(dir);
                }
            }
        } catch (Exception e) {
            log.error("Failed to create application data directory", e);
        }
    }

    static void restrictPosixDirectoryPermissions(Path dir) {
        if (!dir.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        try {
            Files.setPosixFilePermissions(
                    dir,
                    Set.of(
                            PosixFilePermission.OWNER_READ,
                            PosixFilePermission.OWNER_WRITE,
                            PosixFilePermission.OWNER_EXECUTE));
        } catch (Exception e) {
            log.warn("Could not restrict application data directory permissions", e);
        }
    }
}
