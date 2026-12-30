package com.twinfront.server.game;

import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import com.twinfront.shared.protocol.Frames;
import java.io.ByteArrayInputStream;

/** Student 3 的 TCP 测试专用场景；不改正式地图、平衡配置或游戏规则。 */
public final class Student3TransportScenario {
    private final boolean lethal;
    public Student3TransportScenario(boolean lethal) { this.lethal=lethal; }
    private com.twinfront.shared.model.MapConfig map() throws java.io.IOException {
        var m=ConfigLoader.loadMapFromResource("maps/task03-scenario.json");
        m.initialCommanders.get(1).x=16;
        m.initialCommanders.get(1).y=8;
        return m;
    }
    private com.twinfront.shared.model.GameConfig config() throws java.io.IOException {
        var c=ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        if(lethal) { c.units.get("sultan").attackRange=8; c.units.get("sultan").attack=3000; }
        return c;
    }
    public OfficialMatchMetadata metadata() throws java.io.IOException {
        var m=map();
        var hash=ConfigLoader.mapContentSha256(new ByteArrayInputStream(Frames.JSON.writeValueAsBytes(m)));
        return new OfficialMatchMetadata(m.id,m.version,hash,config().version,m.width,m.height);
    }
    public GameEngine create(String room,GameEngine.PlayerSpec a,GameEngine.PlayerSpec b) throws java.io.IOException {
        return new GameEngine(room,config(),map(),metadata().mapHash(),a,b);
    }
}
