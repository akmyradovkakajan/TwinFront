package com.twinfront.frontend.settings;

import com.twinfront.client.settings.LocalSettings;
import com.twinfront.client.settings.SettingsRepository;
import java.io.IOException;
import java.util.Objects;

/** One UI session owns the existing Student 4 settings store; never changes identity on preference edits. */
public final class SettingsSession {
    private final SettingsRepository store;
    private LocalSettings current;

    public SettingsSession(SettingsRepository store) {
        this.store = Objects.requireNonNull(store);
        current = store.load().copy();
    }

    public LocalSettings current() { return current.copy(); }

    /** Restore creates a draft, not a disk write. Cancel therefore leaves preferences unchanged. */
    public LocalSettings defaults() {
        LocalSettings value = new LocalSettings();
        value.playerId = current.playerId;
        value.displayName = "Player-" + current.playerId.substring(0, 4);
        return value;
    }

    public LocalSettings save(String name, String host, String port, int volume, boolean enabled,
                              String mode) throws IOException {
        LocalSettings draft = validate(current, name, host, port, volume, enabled, mode);
        // Update the active preferences only after the atomic write has succeeded.
        current = store.save(draft).copy();
        return current();
    }

    static LocalSettings validate(LocalSettings identity, String name, String host,
                                  String port, int volume, boolean enabled, String mode) {
        name = name == null ? "" : name.strip();
        host = host == null ? "" : host.strip();
        port = port == null ? "" : port.strip();
        if (name.isEmpty() || name.length() > LocalSettings.MAX_DISPLAY_NAME_LENGTH ||
                name.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Display name must contain 1–20 characters, without control characters.");
        if (host.length() > 253 || !host.matches("[A-Za-z0-9.:-]+"))
            throw new IllegalArgumentException("Enter a server hostname or IP address, without spaces or a URL prefix.");
        int portNum;
        try {
            if (!port.matches("[0-9]{1,5}")) throw new NumberFormatException();
            portNum = Integer.parseInt(port);
            if (portNum < 1 || portNum > 65535) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Server port must be 1–65535.");
        }
        if (volume < 0 || volume > 100) throw new IllegalArgumentException("Volume must be 0–100.");
        if (mode == null || !LocalSettings.WINDOW_MODES.contains(mode))
            throw new IllegalArgumentException("Choose a window mode.");
        LocalSettings result = identity.copy();
        result.displayName = name;
        result.serverHost = host;
        result.serverPort = portNum;
        result.masterVolume = volume;
        result.soundEnabled = enabled;
        result.windowMode = mode;
        return result;
    }
}
