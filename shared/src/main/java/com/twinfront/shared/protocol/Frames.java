package com.twinfront.shared.protocol;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** IR-01：四字节大端长度 + 严格 UTF-8 JSON 对象。 */
public final class Frames {
    public static final int VERSION = 2;
    public static final int MAX_LENGTH = 65536;
    public static final String APP_VERSION = "1.0";
    public static final ObjectMapper JSON = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private Frames() {}

    public static ObjectNode message(String type) {
        ObjectNode m = JSON.createObjectNode();
        m.put("protocolVersion", VERSION);
        m.put("type", type);
        m.putObject("payload");
        return m;
    }

    /** readFully 保证半包和粘包不会破坏消息边界。非法帧由连接层断开。 */
    public static ObjectNode read(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 1 || length > MAX_LENGTH) throw new IOException("BAD_FRAME: invalid length");
        byte[] body = new byte[length];
        in.readFully(body);
        String json = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(body)).toString();
        JsonNode node = JSON.readTree(json);
        if (!(node instanceof ObjectNode object)) throw new IOException("BAD_FRAME: expected JSON object");
        return object;
    }

    public static void write(DataOutputStream out, ObjectNode message) throws IOException {
        byte[] body = JSON.writeValueAsBytes(message);
        if (body.length < 1 || body.length > MAX_LENGTH) throw new IOException("BAD_FRAME: invalid length");
        out.writeInt(body.length);
        out.write(body);
        out.flush();
    }
}
