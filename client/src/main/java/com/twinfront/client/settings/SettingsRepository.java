package com.twinfront.client.settings;

import java.io.IOException;

/**
 * The single interface the JavaFX client (Student 1) uses to read and save local settings.
 * Implementations never throw on load: a missing, empty or corrupted file yields valid settings.
 */
public interface SettingsRepository {

    /** Returns valid settings. On first launch (or after the file was deleted) a new Player ID is generated and saved. */
    LocalSettings load();

    /**
     * Validates, normalizes and saves the settings. Invalid fields are replaced by defaults (the Player ID is kept
     * when it is a valid UUID). Returns what was actually stored.
     */
    LocalSettings save(LocalSettings settings) throws IOException;

    /** Reset preferences but retain identity. Use this for ordinary Settings UI reset. */
    LocalSettings resetPreferences() throws IOException;

    /** Explicit identity reset, not ordinary preference reset. Creates a NEW Player ID. */
    LocalSettings reset() throws IOException;
}
