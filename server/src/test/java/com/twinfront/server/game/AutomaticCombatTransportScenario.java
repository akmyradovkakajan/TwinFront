package com.twinfront.server.game;

import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.model.MapConfig;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import com.twinfront.shared.protocol.Frames;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** TCP test fixture only; does not modify the official map. */
public final class AutomaticCombatTransportScenario {
    private MapConfig map() throws IOException {
        var m=ConfigLoader.loadMapFromResource("maps/task03-scenario.json");
        m.initialCommanders.get(0).x=12;m.initialCommanders.get(0).y=8;
        m.initialCommanders.get(1).x=13;m.initialCommanders.get(1).y=8;
        return m;
    }
    public OfficialMatchMetadata metadata() throws IOException {
        var m=map();
        var hash=ConfigLoader.mapContentSha256(new ByteArrayInputStream(Frames.JSON.writeValueAsBytes(m)));
        var c=ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        return new OfficialMatchMetadata(m.id,m.version,hash,c.version,m.width,m.height);
    }
    public GameEngine create(String room,GameEngine.PlayerSpec a,GameEngine.PlayerSpec b) throws IOException {
        return new GameEngine(room,ConfigLoader.loadGameConfigFromResource("config/game-config.json"),map(),metadata().mapHash(),a,b);
    }
}
