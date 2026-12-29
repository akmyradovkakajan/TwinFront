package com.twinfront.client.settings;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** JSON-file implementation of {@link SettingsRepository}. */
public final class LocalSettingsStore implements SettingsRepository {
    private static final Pattern UUID_PATTERN =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final List<String> KNOWN_KEYS = List.of(
            "playerId", "displayName", "serverHost", "serverPort", "masterVolume", "soundEnabled", "windowMode");

    private final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final Path file;
    // Only retained while I/O is failing; a successful read/write clears the fallback.
    private LocalSettings temporary;

    public LocalSettingsStore(Path file) {
        this.file = file;
    }

    /** %USERPROFILE%\.twinfront\settings.json on Windows (user.home elsewhere). */
    public static Path defaultPath() {
        return Path.of(System.getProperty("user.home"), ".twinfront", "settings.json");
    }

    public Path path() { return file; }

    // ------------------------------------------------------------------ load

    @Override
    public synchronized LocalSettings load() {
        try {
            if (!Files.exists(file)) return createAndSaveDefaults();
            byte[] bytes = Files.readAllBytes(file);      // an unreadable file is handled by the outer catch
            JsonNode root;
            try {
                root = mapper.readTree(bytes);
            } catch (IOException e) {                     // corrupted JSON
                return recoverFromCorruption();
            }
            if (root == null || !root.isObject()) return recoverFromCorruption();   // empty file, array, string ...

            Result r = sanitize(root);
            if (r.changed) {                      // rewrite so the file is valid again
                // If an invalid ID could not be persisted earlier, preserve that temporary identity.
                if (temporary != null && !isValidUuid(text(root, "playerId"))) {
                    String generated=r.settings.playerId;
                    r.settings.playerId=temporary.playerId;
                    if(r.settings.displayName.equals(defaultName(generated))) r.settings.displayName=defaultName(temporary.playerId);
                }
                try { write(r.settings); } catch (IOException ignored) {
                    temporary=r.settings.copy(); return r.settings;
                }
            }
            temporary=null;
            return r.settings;
        } catch (IOException e) {
            if (temporary == null) temporary = newDefaults();
            return temporary.copy();
        }
    }

    private LocalSettings createAndSaveDefaults() {
        LocalSettings s = temporary == null ? newDefaults() : temporary.copy();
        try { write(s); temporary=null; }
        catch (IOException ignored) { temporary=s.copy(); }
        return s;
    }

    private LocalSettings recoverFromCorruption() {
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".corrupt"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) { /* best effort backup */ }
        return createAndSaveDefaults();
    }

    // ------------------------------------------------------------------ save / reset

    @Override
    public synchronized LocalSettings save(LocalSettings settings) throws IOException {
        LocalSettings in = settings == null ? new LocalSettings() : settings;
        LocalSettings clean = sanitizeObject(in);
        write(clean);
        temporary=null;
        return clean;
    }

    @Override
    public synchronized LocalSettings reset() throws IOException {
        LocalSettings s = newDefaults();
        write(s);
        temporary=null;
        return s;
    }

    @Override
    public synchronized LocalSettings resetPreferences() throws IOException {
        LocalSettings previous = load();
        LocalSettings defaults = new LocalSettings();
        defaults.playerId = previous.playerId;
        defaults.displayName = defaultName(previous.playerId);
        return save(defaults);
    }

    // ------------------------------------------------------------------ helpers

    private static final class Result {
        final LocalSettings settings; final boolean changed;
        Result(LocalSettings s, boolean c) { settings = s; changed = c; }
    }

    /** Reads every field defensively: a wrong type or an illegal value only replaces that one field. */
    private Result sanitize(JsonNode n) {
        boolean changed = false;
        LocalSettings s = new LocalSettings();

        String id = text(n, "playerId");
        if (isValidUuid(id)) {
            s.playerId = id.toLowerCase();
            if (!s.playerId.equals(id)) changed = true;
        } else { s.playerId = UUID.randomUUID().toString(); changed = true; }

        String name = text(n, "displayName");
        String cleanName = name == null ? null : name.strip();
        if (cleanName != null && !cleanName.isEmpty() && cleanName.length() <= LocalSettings.MAX_DISPLAY_NAME_LENGTH && !hasControlChars(cleanName)) {
            s.displayName = cleanName;
            if (!cleanName.equals(name)) changed = true;
        } else { s.displayName = defaultName(s.playerId); changed = true; }

        String host = text(n, "serverHost");
        String cleanHost = host == null ? null : host.strip();
        if (cleanHost != null && isValidHost(cleanHost)) {
            s.serverHost = cleanHost;
            if (!cleanHost.equals(host)) changed = true;
        } else { s.serverHost = LocalSettings.DEFAULT_SERVER_HOST; changed = true; }

        Integer port = integer(n, "serverPort");
        if (port != null && port >= 1 && port <= 65535) s.serverPort = port;
        else { s.serverPort = LocalSettings.DEFAULT_SERVER_PORT; changed = true; }

        Integer vol = integer(n, "masterVolume");
        if (vol != null && vol >= 0 && vol <= 100) s.masterVolume = vol;
        else { s.masterVolume = LocalSettings.DEFAULT_VOLUME; changed = true; }

        JsonNode snd = n.get("soundEnabled");
        if (snd != null && snd.isBoolean()) s.soundEnabled = snd.asBoolean();
        else { s.soundEnabled = true; changed = true; }

        String wm = text(n, "windowMode");
        if (wm != null && LocalSettings.WINDOW_MODES.contains(wm)) s.windowMode = wm;
        else { s.windowMode = LocalSettings.DEFAULT_WINDOW_MODE; changed = true; }

        // any extra key (for example a reconnect token somebody added by hand) is dropped on rewrite
        var names = n.fieldNames();
        while (names.hasNext()) if (!KNOWN_KEYS.contains(names.next())) changed = true;
        return new Result(s, changed);
    }

    private LocalSettings sanitizeObject(LocalSettings in) {
        LocalSettings s = new LocalSettings();
        s.playerId = isValidUuid(in.playerId) ? in.playerId.toLowerCase() : UUID.randomUUID().toString();
        String name = in.displayName == null ? "" : in.displayName.strip();
        s.displayName = (!name.isEmpty() && name.length() <= LocalSettings.MAX_DISPLAY_NAME_LENGTH && !hasControlChars(name))
                ? name : defaultName(s.playerId);
        String host = in.serverHost == null ? "" : in.serverHost.strip();
        s.serverHost = isValidHost(host) ? host : LocalSettings.DEFAULT_SERVER_HOST;
        s.serverPort = (in.serverPort >= 1 && in.serverPort <= 65535) ? in.serverPort : LocalSettings.DEFAULT_SERVER_PORT;
        s.masterVolume = (in.masterVolume >= 0 && in.masterVolume <= 100) ? in.masterVolume : LocalSettings.DEFAULT_VOLUME;
        s.soundEnabled = in.soundEnabled;
        s.windowMode = in.windowMode != null && LocalSettings.WINDOW_MODES.contains(in.windowMode) ? in.windowMode : LocalSettings.DEFAULT_WINDOW_MODE;
        return s;
    }

    private LocalSettings newDefaults() {
        LocalSettings s = new LocalSettings();
        s.playerId = UUID.randomUUID().toString();
        s.displayName = defaultName(s.playerId);
        return s;
    }

    private static String defaultName(String playerId) {
        return "Player-" + playerId.substring(0, 4);
    }

    static boolean isValidUuid(String s) {
        if (s == null || !UUID_PATTERN.matcher(s).matches()) return false;
        try { UUID.fromString(s); return true; } catch (IllegalArgumentException e) { return false; }
    }

    static boolean isValidHost(String h) {
        if (h == null || h.isEmpty() || h.length() > 253) return false;
        for (int i = 0; i < h.length(); i++) {
            char c = h.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == ':';
            if (!ok) return false;     // no spaces, slashes, quotes ...
        }
        return true;
    }

    private static boolean hasControlChars(String s) {
        for (int i = 0; i < s.length(); i++) if (Character.isISOControl(s.charAt(i))) return true;
        return false;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return (v != null && v.isTextual()) ? v.asText() : null;
    }

    private static Integer integer(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return (v != null && v.isInt()) ? v.asInt() : null;
    }

    /** Writes through a temp file and an atomic move so a crash never leaves a half-written settings file. */
    private void write(LocalSettings s) throws IOException {
        Path dir = file.toAbsolutePath().getParent();
        if (dir != null) Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, "settings-", ".tmp");
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), s);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
