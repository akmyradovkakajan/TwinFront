package com.twinfront.client.settings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** Local JSON configuration and Player ID management (SRS V1.4 FR-003, FR-004, DR-06). */
class LocalSettingsStoreTest {
    @TempDir Path dir;

    private Path file() { return dir.resolve("cfg").resolve("settings.json"); }
    private LocalSettingsStore store() { return new LocalSettingsStore(file()); }
    private static String read(Path p) throws Exception { return Files.readString(p, StandardCharsets.UTF_8); }

    private static void assertValid(LocalSettings s) {
        assertNotNull(s.playerId);
        assertEquals(s.playerId, UUID.fromString(s.playerId).toString());   // canonical lower-case UUID
        assertNotNull(s.displayName);
        assertFalse(s.displayName.isBlank());
        assertTrue(s.displayName.length() <= LocalSettings.MAX_DISPLAY_NAME_LENGTH);
        assertNotNull(s.serverHost);
        assertTrue(s.serverPort >= 1 && s.serverPort <= 65535);
        assertTrue(s.masterVolume >= 0 && s.masterVolume <= 100);
        assertTrue(LocalSettings.WINDOW_MODES.contains(s.windowMode));
    }

    // ---- 1. first launch generates a legal UUID
    @Test void firstLaunchGeneratesLegalUuidAndCreatesFile() throws Exception {
        LocalSettings s = store().load();
        assertValid(s);
        assertTrue(Files.exists(file()), "settings file must be created on first launch");
    }

    // ---- 2. restart keeps the Player ID and the settings
    @Test void playerIdAndSettingsSurviveRestart() throws Exception {
        LocalSettingsStore first = store();
        LocalSettings s = first.load();
        String id = s.playerId;
        s.displayName = "Mehmet";
        s.serverHost = "192.168.1.20";
        s.serverPort = 7777;
        s.masterVolume = 35;
        s.soundEnabled = false;
        s.windowMode = "fullscreen";
        first.save(s);

        LocalSettings again = store().load();            // a brand new store object = a new client start
        assertEquals(id, again.playerId);
        assertEquals("Mehmet", again.displayName);
        assertEquals("192.168.1.20", again.serverHost);
        assertEquals(7777, again.serverPort);
        assertEquals(35, again.masterVolume);
        assertFalse(again.soundEnabled);
        assertEquals("fullscreen", again.windowMode);
    }

    @Test void loadingTwiceReturnsSamePlayerId() throws Exception {
        LocalSettingsStore st = store();
        assertEquals(st.load().playerId, st.load().playerId);
    }

    // ---- 3. deleting the file regenerates it
    @Test void deletedFileIsRegenerated() throws Exception {
        LocalSettingsStore st = store();
        String oldId = st.load().playerId;
        Files.delete(file());
        LocalSettings s = st.load();
        assertValid(s);
        assertNotEquals(oldId, s.playerId, "a new Player ID is generated after the file was deleted");
        assertTrue(Files.exists(file()));
    }

    @Test void resetCreatesNewPlayerIdAndDefaults() throws Exception {
        LocalSettingsStore st = store();
        LocalSettings s = st.load();
        s.masterVolume = 5;
        st.save(s);
        LocalSettings r = st.reset();
        assertValid(r);
        assertNotEquals(s.playerId, r.playerId);
        assertEquals(LocalSettings.DEFAULT_VOLUME, r.masterVolume);
        assertEquals(r.playerId, store().load().playerId);
    }

    // ---- 4. missing / corrupted / illegal content is handled safely
    @Test void missingDirectoryIsCreated() throws Exception {
        assertFalse(Files.exists(file().getParent()));
        assertValid(store().load());
        assertTrue(Files.isDirectory(file().getParent()));
    }

    @Test void corruptedJsonIsRecovered() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{ this is not json ", StandardCharsets.UTF_8);
        LocalSettings s = store().load();
        assertValid(s);
        assertTrue(Files.exists(file().resolveSibling("settings.json.corrupt")), "the broken file is kept as a backup");
        assertEquals(s.playerId, store().load().playerId, "the regenerated file is valid and stable");
    }

    @Test void emptyFileIsRecovered() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "", StandardCharsets.UTF_8);
        assertValid(store().load());
    }

    @Test void nonObjectJsonIsRecovered() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "[1,2,3]", StandardCharsets.UTF_8);
        assertValid(store().load());
        Files.writeString(file(), "\"hello\"", StandardCharsets.UTF_8);
        assertValid(store().load());
        Files.writeString(file(), "null", StandardCharsets.UTF_8);
        assertValid(store().load());
    }

    @Test void missingFieldsGetDefaultsAndKeepValidPlayerId() throws Exception {
        String id = UUID.randomUUID().toString();
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"playerId\":\"" + id + "\"}", StandardCharsets.UTF_8);
        LocalSettings s = store().load();
        assertValid(s);
        assertEquals(id, s.playerId);
        assertEquals(LocalSettings.DEFAULT_VOLUME, s.masterVolume);
        assertEquals(LocalSettings.DEFAULT_WINDOW_MODE, s.windowMode);
        assertTrue(s.soundEnabled);
    }

    @Test void illegalValuesAreReplacedButValidOnesKept() throws Exception {
        String id = UUID.randomUUID().toString();
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"playerId\":\"" + id + "\",\"displayName\":\"Ayse\","
                + "\"serverHost\":\"play.example.com\",\"serverPort\":70000,\"masterVolume\":150,"
                + "\"soundEnabled\":\"yes\",\"windowMode\":\"3d\"}", StandardCharsets.UTF_8);
        LocalSettings s = store().load();
        assertValid(s);
        assertEquals(id, s.playerId);
        assertEquals("Ayse", s.displayName);
        assertEquals("play.example.com", s.serverHost);
        assertEquals(LocalSettings.DEFAULT_SERVER_PORT, s.serverPort);
        assertEquals(LocalSettings.DEFAULT_VOLUME, s.masterVolume);
        assertTrue(s.soundEnabled);
        assertEquals(LocalSettings.DEFAULT_WINDOW_MODE, s.windowMode);
    }

    @Test void negativeVolumeAndZeroPortRejected() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"playerId\":\"" + UUID.randomUUID() + "\",\"masterVolume\":-1,\"serverPort\":0}", StandardCharsets.UTF_8);
        LocalSettings s = store().load();
        assertEquals(LocalSettings.DEFAULT_VOLUME, s.masterVolume);
        assertEquals(LocalSettings.DEFAULT_SERVER_PORT, s.serverPort);
    }

    @Test void wrongTypesDoNotThrow() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"playerId\":12345,\"displayName\":[1],\"serverHost\":{},\"serverPort\":\"80\","
                + "\"masterVolume\":80.5,\"soundEnabled\":1,\"windowMode\":false}", StandardCharsets.UTF_8);
        assertValid(store().load());
    }

    @Test void volumeBoundariesAreAccepted() throws Exception {
        LocalSettingsStore st = store();
        LocalSettings s = st.load();
        s.masterVolume = 0; assertEquals(0, st.save(s).masterVolume);
        s.masterVolume = 100; assertEquals(100, st.save(s).masterVolume);
        s.masterVolume = 101; assertEquals(LocalSettings.DEFAULT_VOLUME, st.save(s).masterVolume);
        s.masterVolume = -1; assertEquals(LocalSettings.DEFAULT_VOLUME, st.save(s).masterVolume);
    }

    @Test void invalidPlayerIdIsReplacedByValidUuid() throws Exception {
        for (String bad : new String[]{"", "not-a-uuid", "1-1-1-1-1", "12345678-1234-1234-1234-12345678901g", "12345678123412341234123456789012"}) {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), "{\"playerId\":\"" + bad + "\"}", StandardCharsets.UTF_8);
            LocalSettings s = store().load();
            assertValid(s);
            assertNotEquals(bad, s.playerId);
        }
    }

    @Test void upperCaseUuidIsNormalizedAndKept() throws Exception {
        UUID id = UUID.randomUUID();
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"playerId\":\"" + id.toString().toUpperCase() + "\"}", StandardCharsets.UTF_8);
        assertEquals(id.toString(), store().load().playerId);
    }

    @Test void saveSanitizesIllegalInput() throws Exception {
        LocalSettingsStore st = store();
        LocalSettings bad = new LocalSettings();
        bad.playerId = "garbage";
        bad.displayName = "   ";
        bad.serverHost = "bad host/with spaces";
        bad.serverPort = -5;
        bad.masterVolume = 999;
        bad.windowMode = null;
        LocalSettings saved = st.save(bad);
        assertValid(saved);
        assertEquals(saved.playerId, store().load().playerId);
    }

    @Test void tooLongDisplayNameReplaced() throws Exception {
        LocalSettingsStore st = store();
        LocalSettings s = st.load();
        s.displayName = "x".repeat(LocalSettings.MAX_DISPLAY_NAME_LENGTH + 1);
        assertTrue(st.save(s).displayName.length() <= LocalSettings.MAX_DISPLAY_NAME_LENGTH);
    }

    @Test void saveNullIsSafe() throws Exception {
        assertValid(store().save(null));
    }

    // ---- 5. the reconnect token never reaches the config file
    @Test void reconnectTokenIsNeverWrittenToDisk() throws Exception {
        SessionTokenHolder holder = new SessionTokenHolder();
        holder.set("SECRET-RECONNECT-TOKEN-123");
        LocalSettingsStore st = store();
        LocalSettings s = st.load();
        s.displayName = "Tester";
        st.save(s);
        String text = read(file());
        assertFalse(text.contains("SECRET-RECONNECT-TOKEN-123"));
        assertFalse(text.toLowerCase().contains("token"));
        assertTrue(holder.hasToken());
        assertEquals("SECRET-RECONNECT-TOKEN-123", holder.get());
        holder.clear();
        assertFalse(holder.hasToken());
        assertNull(holder.get());
    }

    @Test void onlyTheSevenSettingsAreStored() throws Exception {
        store().load();
        String text = read(file());
        for (String key : new String[]{"playerId", "displayName", "serverHost", "serverPort", "masterVolume", "soundEnabled", "windowMode"})
            assertTrue(text.contains("\"" + key + "\""), key);
        assertEquals(7, text.chars().filter(c -> c == ':').count(), "exactly seven key/value pairs");
    }

    @Test void tokenAddedByHandIsRemovedOnLoad() throws Exception {
        String id = UUID.randomUUID().toString();
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"playerId\":\"" + id + "\",\"reconnectToken\":\"abc123\",\"displayName\":\"Ali\","
                + "\"serverHost\":\"127.0.0.1\",\"serverPort\":9000,\"masterVolume\":50,\"soundEnabled\":true,\"windowMode\":\"windowed\"}", StandardCharsets.UTF_8);
        LocalSettings s = store().load();
        assertEquals(id, s.playerId);
        assertFalse(read(file()).contains("abc123"), "unknown keys such as a token are dropped when the file is rewritten");
    }

    @Test void tokenHolderToStringDoesNotLeakToken() {
        SessionTokenHolder h = new SessionTokenHolder();
        h.set("topsecret");
        assertFalse(h.toString().contains("topsecret"));
    }

    // ---- misc
    @Test void copyIsIndependent() throws Exception {
        LocalSettings a = store().load();
        LocalSettings b = a.copy();
        b.masterVolume = 1;
        assertNotEquals(a.masterVolume, b.masterVolume);
    }

    @Test void defaultPathPointsToUserHome() {
        assertTrue(LocalSettingsStore.defaultPath().toString().contains(".twinfront"));
        assertTrue(LocalSettingsStore.defaultPath().endsWith("settings.json"));
    }

    @Test void noTemporaryFileLeftBehind() throws Exception {
        LocalSettingsStore st = store();
        st.save(st.load());
        assertFalse(Files.exists(file().resolveSibling("settings.json.tmp")));
    }
    @Test void defaultPortMatchesServerButCustomPortSurvives() throws Exception {
        LocalSettingsStore st=store();
        LocalSettings settings=st.load();
        assertEquals(7777,settings.serverPort);
        settings.serverPort=9000;
        st.save(settings);
        assertEquals(9000,store().load().serverPort);
    }

    @Test void preferencesResetRetainsIdentityAndPersists() throws Exception {
        LocalSettingsStore st=store();
        LocalSettings original=st.load();
        original.masterVolume=11; original.soundEnabled=false; original.windowMode="fullscreen";
        original.serverHost="example.org"; original.serverPort=9000;
        st.save(original);
        LocalSettings reset=st.resetPreferences();
        assertEquals(original.playerId,reset.playerId);
        assertEquals(7777,reset.serverPort); assertEquals(80,reset.masterVolume);
        assertTrue(reset.soundEnabled); assertEquals("windowed",reset.windowMode);
        assertEquals(original.playerId,store().load().playerId);
        assertEquals(80,store().load().masterVolume);
    }

    @Test void malformedDuplicateAndTrailingJsonAreRecovered() throws Exception {
        LocalSettingsStore st=store();
        st.load();
        Files.writeString(file(),"{\"playerId\":\"a\",\"playerId\":\"b\"}");
        assertValid(st.load());
        assertTrue(Files.exists(file().resolveSibling("settings.json.corrupt")));
        Files.writeString(file(),"{} {}");
        assertValid(st.load());
        assertEquals(st.load().playerId,store().load().playerId);
    }

    @Test void successfulWritesLeaveNoTemporaryFiles() throws Exception {
        LocalSettingsStore st=store();
        st.save(st.load()); st.resetPreferences(); st.reset();
        try(var entries=Files.list(file().getParent())){
            assertEquals(java.util.List.of("settings.json"),entries.map(x->x.getFileName().toString()).sorted().toList());
        }
    }

    @Test void failedDiskWritesKeepTemporaryIdentityUntilRecovery() throws Exception {
        // A regular file where the directory must be makes writes fail on every OS.
        Files.writeString(file().getParent(),"not a directory");
        LocalSettingsStore st=store();
        String id=st.load().playerId;
        assertEquals(id,st.load().playerId);
        assertThrows(java.io.IOException.class,()->st.save(st.load()));
        Files.delete(file().getParent());
        assertEquals(id,st.load().playerId);
        assertEquals(id,store().load().playerId);
        Files.delete(file());
        assertNotEquals(id,st.load().playerId);
    }
}
