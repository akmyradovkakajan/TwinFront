package com.twinfront.shared.protocol;

import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.model.GameConfig;
import com.twinfront.shared.model.MapConfig;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Student 3 网络侧统一读取正式地图与平衡元数据；配置定义及摘要算法由 Student 4 维护。 */
public record OfficialMatchMetadata(String mapId, String mapVersion, String mapHash,
                                    String balanceVersion, int width, int height) {
    public static final String MAP_RESOURCE = "maps/default.json";
    public static final String DIGEST_RESOURCE = "maps/default.sha256";
    public static final String BALANCE_RESOURCE = "config/game-config.json";

    public static OfficialMatchMetadata loadDefault() throws IOException {
        byte[] bytes;
        String expected;
        try (InputStream in = resource(MAP_RESOURCE)) { bytes = in.readAllBytes(); }
        try (InputStream in = resource(DIGEST_RESOURCE)) {
            expected = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        }
        return validate(bytes, expected, ConfigLoader.loadGameConfigFromResource(BALANCE_RESOURCE));
    }

    /** 验证同一份地图字节，不使用原始文件字节 SHA-256，不写死地图版本或平衡值。 */
    public static OfficialMatchMetadata validate(byte[] bytes, String expectedHash, GameConfig balance) throws IOException {
        if (bytes == null || balance == null || expectedHash == null ||
                !expectedHash.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("Invalid map metadata");
        }
        byte[] copy = bytes.clone();
        String actual = ConfigLoader.mapContentSha256(new ByteArrayInputStream(copy));
        if (!actual.equals(expectedHash.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Map content digest mismatch");
        }
        MapConfig map = ConfigLoader.loadMap(new ByteArrayInputStream(copy));
        ConfigLoader.validateAll(balance, map);
        return new OfficialMatchMetadata(map.id, map.version, actual, balance.version, map.width, map.height);
    }

    private static InputStream resource(String path) throws IOException {
        InputStream in = OfficialMatchMetadata.class.getClassLoader().getResourceAsStream(path);
        if (in == null) throw new IOException("Missing resource: " + path);
        return in;
    }
}
