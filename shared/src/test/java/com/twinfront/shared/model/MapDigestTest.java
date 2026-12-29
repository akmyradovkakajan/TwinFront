package com.twinfront.shared.model;

import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

/** Map version and SHA-256 digest (review item 5). */
class MapDigestTest {

    private static String resourceText(String path) throws Exception {
        try (var in = MapDigestTest.class.getClassLoader().getResourceAsStream(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String digestOf(String json) throws Exception {
        return ConfigLoader.mapContentSha256(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test void shippedMapMatchesPublishedDigest() throws Exception {
        assertDoesNotThrow(() -> ConfigLoader.verifyMapDigest("maps/default.json", "maps/default.sha256"));
    }

    @Test void mapHasVersion() throws Exception {
        assertEquals("2.2", TestSupport.map().version);
    }

    @Test void digestIsHexSha256() throws Exception {
        assertTrue(digestOf(resourceText("maps/default.json")).matches("[0-9a-f]{64}"));
    }

    @Test void digestIgnoresLineEndingsAndIndentation() throws Exception {
        String original = resourceText("maps/default.json");
        String crlf = original.replace("\n", "\r\n");
        String compact = TestSupport.MAPPER.readTree(original).toString();
        String bom = "\uFEFF" + original;
        String expected = digestOf(original);
        assertEquals(expected, digestOf(crlf));
        assertEquals(expected, digestOf(compact));
        assertEquals(expected, ConfigLoader.mapContentSha256(new ByteArrayInputStream(bom.getBytes(StandardCharsets.UTF_8))));
    }

    @Test void digestChangesWhenContentChanges() throws Exception {
        String original = resourceText("maps/default.json");
        assertNotEquals(digestOf(original), digestOf(original.replace("\"amount\": 600", "\"amount\": 601")));
        assertNotEquals(digestOf(original), digestOf(original.replace("\"version\": \"2.2\"", "\"version\": \"2.3\"")));
    }

    @Test void digestIgnoresKeyOrder() throws Exception {
        assertEquals(digestOf("{\"a\":1,\"b\":[1,2],\"c\":{\"x\":true,\"y\":null}}"),
                     digestOf("{\"c\":{\"y\":null,\"x\":true},\"b\":[1,2],\"a\":1}"));
    }

    @Test void arrayOrderMatters() throws Exception {
        assertNotEquals(digestOf("{\"b\":[1,2]}"), digestOf("{\"b\":[2,1]}"));
    }

    @Test void tamperedMapFailsVerification() throws Exception {
        // a digest file that belongs to some other content must be rejected
        assertThrows(IllegalArgumentException.class,
                () -> ConfigLoader.verifyMapDigest("maps/default.json", "maps/tampered.sha256"));
    }

    @Test void nonObjectMapRejected() {
        assertThrows(IllegalArgumentException.class, () -> digestOf("[1,2,3]"));
    }
}
