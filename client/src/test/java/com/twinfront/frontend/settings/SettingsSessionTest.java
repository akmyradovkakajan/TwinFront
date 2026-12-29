package com.twinfront.frontend.settings;

import com.twinfront.client.settings.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class SettingsSessionTest {
    @TempDir Path temporary;

    @Test void persistsEveryPreferenceAndRetainsIdentityOnReload() throws Exception {
        Path file=temporary.resolve("settings.json");
        var session=new SettingsSession(new LocalSettingsStore(file));
        String id=session.current().playerId;
        var saved=session.save("  Kakajan  ","  game.example.org  "," 7777 ",37,false,"borderless");
        assertEquals(id,saved.playerId);assertEquals("Kakajan",saved.displayName);
        var loaded=new SettingsSession(new LocalSettingsStore(file)).current();
        assertEquals(id,loaded.playerId);assertEquals("Kakajan",loaded.displayName);
        assertEquals("game.example.org",loaded.serverHost);assertEquals(7777,loaded.serverPort);
        assertEquals(37,loaded.masterVolume);assertFalse(loaded.soundEnabled);assertEquals("borderless",loaded.windowMode);
    }

    @Test void invalidValuesDoNotWriteOrChangeCurrentPreferences() throws Exception {
        Path file=temporary.resolve("settings.json");
        var session=new SettingsSession(new LocalSettingsStore(file));
        session.save("Player","127.0.0.1","7777",62,true,"windowed");
        assertThrows(IllegalArgumentException.class,()->session.save("","localhost","7777",0,false,"fullscreen"));
        assertThrows(IllegalArgumentException.class,()->session.save("Player","https://server","7777",0,false,"fullscreen"));
        assertThrows(IllegalArgumentException.class,()->session.save("Player","localhost","65536",0,false,"fullscreen"));
        assertThrows(IllegalArgumentException.class,()->session.save("Player","localhost","0",0,false,"fullscreen"));
        assertThrows(IllegalArgumentException.class,()->session.save("Player","localhost","7777",101,false,"fullscreen"));
        assertThrows(IllegalArgumentException.class,()->session.save("Player","localhost","7777",0,false,"invalid"));
        assertThrows(IllegalArgumentException.class,()->session.save("A\nB","localhost","7777",0,false,"fullscreen"));
        assertEquals(62,session.current().masterVolume);
        assertEquals(62,new LocalSettingsStore(file).load().masterVolume);
    }

    @Test void defaultsAreOnlyDraftAndKeepStableIdentity() throws Exception {
        Path file=temporary.resolve("settings.json");
        var session=new SettingsSession(new LocalSettingsStore(file));
        var previous=session.save("Custom","10.0.0.2","9000",12,false,"fullscreen");
        var defaults=session.defaults();
        assertEquals(previous.playerId,defaults.playerId);
        assertEquals(80,defaults.masterVolume);assertEquals("windowed",defaults.windowMode);
        assertEquals("Custom",session.current().displayName);
        assertEquals("Custom",new LocalSettingsStore(file).load().displayName);
        var saved=session.save(defaults.displayName,defaults.serverHost,Integer.toString(defaults.serverPort),
                defaults.masterVolume,defaults.soundEnabled,defaults.windowMode);
        assertEquals(previous.playerId,saved.playerId);assertTrue(saved.soundEnabled);
    }

    @Test void currentIsAnIndependentCopy() {
        var session=new SettingsSession(new LocalSettingsStore(temporary.resolve("settings.json")));
        String id=session.current().playerId;
        var copy=session.current();copy.playerId="another";copy.masterVolume=0;
        assertEquals(id,session.current().playerId);assertEquals(80,session.current().masterVolume);
    }

    @Test void failedDiskWriteDoesNotApplyDraft() {
        LocalSettings initial=new LocalSettings();
        initial.playerId="00000000-0000-4000-8000-000000000001";initial.displayName="Original";
        SettingsRepository failing=new SettingsRepository(){
            public LocalSettings load(){return initial.copy();}
            public LocalSettings save(LocalSettings v)throws IOException{throw new IOException("test");}
            public LocalSettings reset() throws IOException{throw new IOException("test");}
            public LocalSettings resetPreferences() throws IOException{throw new IOException("test");}
        };
        var session=new SettingsSession(failing);
        assertThrows(IOException.class,()->session.save("New","localhost","7777",0,false,"fullscreen"));
        assertEquals("Original",session.current().displayName);assertTrue(session.current().soundEnabled);
    }
}
