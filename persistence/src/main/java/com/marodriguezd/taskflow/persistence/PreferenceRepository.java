package com.marodriguezd.taskflow.persistence;

import com.marodriguezd.taskflow.domain.UserPreferences;
import com.marodriguezd.taskflow.domain.WindowGeometry;
import java.util.Optional;

/** Repository interface for managing user preferences and window geometry persistence. */
public interface PreferenceRepository {

    /**
     * Reads all stored preferences. A preference that was never stored falls back to its built-in
     * default, except always-on-top, which falls back to the given platform default. A stored value
     * that cannot be parsed also falls back to its default: an unparsable glass opacity is logged
     * as a warning, while an unknown theme code or boolean value falls back silently.
     *
     * @param defaultAlwaysOnTop the always-on-top value to use when none is stored
     * @return the stored preferences, completed with defaults where needed
     * @throws PersistenceException if the preferences cannot be read
     */
    UserPreferences loadPreferences(boolean defaultAlwaysOnTop);

    /**
     * Stores all preferences, in a single transaction. Each value is upserted by key: an existing
     * stored value is replaced, a missing one is inserted.
     *
     * @param preferences the preferences to store
     * @throws PersistenceException if the write fails
     */
    void savePreferences(UserPreferences preferences);

    /**
     * Reads the stored window geometry.
     *
     * @return the geometry, or empty if any of its four values is missing or cannot be parsed
     * @throws PersistenceException if the preferences cannot be read
     */
    Optional<WindowGeometry> loadGeometry();

    /**
     * Stores the window geometry (position and size), in a single transaction.
     *
     * @param geometry the geometry to store
     * @throws PersistenceException if the write fails
     */
    void saveGeometry(WindowGeometry geometry);
}
