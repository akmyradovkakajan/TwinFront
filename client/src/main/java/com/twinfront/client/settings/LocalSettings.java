package com.twinfront.client.settings;

import java.util.Set;

/**
 * Local client settings stored as JSON (SRS V1.4 DR-06 / FR-003 / FR-004).
 *
 * Only these seven fields are ever written to disk. The reconnect token is deliberately NOT a field here:
 * it lives in {@link SessionTokenHolder} (memory only).
 */
public final class LocalSettings {
    public static final Set<String> WINDOW_MODES = Set.of("windowed", "fullscreen", "borderless");
    public static final String DEFAULT_SERVER_HOST = "127.0.0.1";
    public static final int DEFAULT_SERVER_PORT = 9000;
    public static final int DEFAULT_VOLUME = 80;
    public static final String DEFAULT_WINDOW_MODE = "windowed";
    public static final int MAX_DISPLAY_NAME_LENGTH = 20;

    /** UUID, generated on first launch; used only to identify the player (not authentication). */
    public String playerId;
    public String displayName;
    public String serverHost = DEFAULT_SERVER_HOST;
    public int serverPort = DEFAULT_SERVER_PORT;
    /** 0-100. */
    public int masterVolume = DEFAULT_VOLUME;
    public boolean soundEnabled = true;
    /** One of {@link #WINDOW_MODES}. */
    public String windowMode = DEFAULT_WINDOW_MODE;

    public LocalSettings() {}

    public LocalSettings copy() {
        LocalSettings c = new LocalSettings();
        c.playerId = playerId;
        c.displayName = displayName;
        c.serverHost = serverHost;
        c.serverPort = serverPort;
        c.masterVolume = masterVolume;
        c.soundEnabled = soundEnabled;
        c.windowMode = windowMode;
        return c;
    }
}
