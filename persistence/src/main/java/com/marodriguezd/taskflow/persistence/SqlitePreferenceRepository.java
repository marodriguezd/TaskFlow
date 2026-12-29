package com.marodriguezd.taskflow.persistence;

import com.marodriguezd.taskflow.domain.ThemeMode;
import com.marodriguezd.taskflow.domain.UserPreferences;
import com.marodriguezd.taskflow.domain.WindowGeometry;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** SQLite implementation of PreferenceRepository. */
public class SqlitePreferenceRepository implements PreferenceRepository {

    private static final Logger log = LoggerFactory.getLogger(SqlitePreferenceRepository.class);
    private static final String UPSERT_PREFERENCE_SQL =
            "INSERT INTO preferences (pref_key, pref_value) VALUES (?, ?) "
                    + "ON CONFLICT(pref_key) DO UPDATE SET pref_value = excluded.pref_value";

    private final DatabaseManager databaseManager;

    /**
     * Creates the repository on top of the given database manager.
     *
     * @param databaseManager source of database connections
     */
    public SqlitePreferenceRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Preferences are stored as plain key/value rows; this method reads them all at once and
     * interprets each key, applying the documented defaults for anything missing or unparsable. The
     * stored language tag is passed through untouched: choosing a language on first run is the
     * caller's job, not the repository's.
     */
    @Override
    public UserPreferences loadPreferences(boolean defaultAlwaysOnTop) {
        Map<String, String> map = getAllPreferences();
        String themeStr = map.getOrDefault("theme", "dark");
        ThemeMode theme = ThemeMode.fromCode(themeStr);

        boolean alwaysOnTop = defaultAlwaysOnTop;
        if (map.containsKey("always_on_top")) {
            alwaysOnTop = Boolean.parseBoolean(map.get("always_on_top"));
        }

        boolean soundEnabled = true;
        if (map.containsKey("sound_enabled")) {
            soundEnabled = Boolean.parseBoolean(map.get("sound_enabled"));
        }

        // UI language tag as stored ("" = never chosen; first-run detection happens upstream).
        // The repository never interprets the value — it stays bundle-free.
        String language = map.getOrDefault("language", "");

        double glassOpacity = UserPreferences.DEFAULT_GLASS_OPACITY;
        if (map.containsKey("glass_opacity")) {
            try {
                glassOpacity = Double.parseDouble(map.get("glass_opacity"));
            } catch (NumberFormatException e) {
                log.warn("Failed to parse glass_opacity from database: {}", e.getMessage());
            }
        }

        return new UserPreferences(theme, alwaysOnTop, soundEnabled, language, glassOpacity);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Each key is written with an upsert ({@code INSERT ... ON CONFLICT DO UPDATE}), so saving
     * never needs to know which keys already exist.
     */
    @Override
    public void savePreferences(UserPreferences preferences) {
        databaseManager.inTransaction(conn -> {
            try (PreparedStatement stmt = conn.prepareStatement(UPSERT_PREFERENCE_SQL)) {
                savePreference(stmt, "theme", preferences.theme().getCode());
                savePreference(stmt, "always_on_top", String.valueOf(preferences.alwaysOnTop()));
                savePreference(stmt, "sound_enabled", String.valueOf(preferences.soundEnabled()));
                savePreference(stmt, "language", preferences.language());
                savePreference(stmt, "glass_opacity", String.valueOf(preferences.glassOpacity()));
            }
            return null;
        });
    }

    /** {@inheritDoc} */
    @Override
    public Optional<WindowGeometry> loadGeometry() {
        Map<String, String> map = getAllPreferences();
        if (map.containsKey("geo_x")
                && map.containsKey("geo_y")
                && map.containsKey("geo_width")
                && map.containsKey("geo_height")) {
            try {
                double x = Double.parseDouble(map.get("geo_x"));
                double y = Double.parseDouble(map.get("geo_y"));
                double width = Double.parseDouble(map.get("geo_width"));
                double height = Double.parseDouble(map.get("geo_height"));
                return Optional.of(new WindowGeometry(x, y, width, height));
            } catch (NumberFormatException e) {
                log.warn("Failed to parse window geometry from database: {}", e.getMessage());
            }
        }
        return Optional.empty();
    }

    /**
     * {@inheritDoc}
     *
     * <p>The four values are written as one batch inside the transaction, so a geometry is never
     * stored half-updated.
     */
    @Override
    public void saveGeometry(WindowGeometry geometry) {
        databaseManager.inTransaction(conn -> {
            try (PreparedStatement stmt = conn.prepareStatement(UPSERT_PREFERENCE_SQL)) {
                addGeometryBatch(stmt, "geo_x", geometry.x());
                addGeometryBatch(stmt, "geo_y", geometry.y());
                addGeometryBatch(stmt, "geo_width", geometry.width());
                addGeometryBatch(stmt, "geo_height", geometry.height());
                stmt.executeBatch();
            }
            return null;
        });
    }

    private void addGeometryBatch(PreparedStatement stmt, String key, double value)
            throws SQLException {
        stmt.setString(1, key);
        stmt.setString(2, String.valueOf(value));
        stmt.addBatch();
    }

    private Map<String, String> getAllPreferences() {
        Map<String, String> result = new HashMap<>();
        String sql = "SELECT pref_key, pref_value FROM preferences";
        try (Connection conn = databaseManager.getConnection();
                PreparedStatement stmt = conn.prepareStatement(sql);
                ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                result.put(rs.getString("pref_key"), rs.getString("pref_value"));
            }
        } catch (SQLException e) {
            log.error("Error reading preferences from database", e);
            throw new PersistenceException("Could not read preferences", e);
        }
        return result;
    }

    private void savePreference(PreparedStatement stmt, String key, String value)
            throws SQLException {
        stmt.setString(1, key);
        stmt.setString(2, value);
        stmt.executeUpdate();
    }
}
