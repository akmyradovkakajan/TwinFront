package com.twinfront.server.net;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 比赛重连凭据的独立内存组件。RoomService通过以下接口接入：
 * GAME_STARTED时issue；检测断线时markDisconnected；恢复时redeem；
 * 同Tick玩法结算前collectExpired；终局invalidateRoom。
 * 不在大厅发放令牌，不改变游戏状态或替代GameEngine。
 */
public final class ReconnectRegistry {
    public static final long WINDOW_NANOS = Duration.ofSeconds(30).toNanos();
    private final SecureRandom random = new SecureRandom();
    private final Map<PlayerKey, Entry> entries = new HashMap<>();

    /** roomId + playerId唯一绑定；比赛房间ID不得在有效期内复用。 */
    public record PlayerKey(String roomId, String playerId) {
        public PlayerKey {
            if (roomId == null || !roomId.matches("[1-9][0-9]{5}"))
                throw new IllegalArgumentException("Invalid room ID");
            Objects.requireNonNull(playerId, "playerId");
            if (!java.util.UUID.fromString(playerId).toString().equals(playerId))
                throw new IllegalArgumentException("Invalid player ID");
        }
    }
    public enum Status { OK, TOKEN_INVALID, INVALID_STATE }
    /** 返回的明文只供本人的单播；禁止序列化或记录此对象的全部字段。 */
    public record Grant(int slot, String token) {
        @Override public String toString() { return "Grant[slot=" + slot + ", token=REDACTED]"; }
    }
    public record Result(Status status, Grant grant) {}
    private static final class Entry {
        final int slot;
        byte[] digest;
        boolean disconnected;
        long disconnectedAt;
        boolean expiredReported;
        Entry(int slot, byte[] digest) { this.slot = slot; this.digest = digest; }
    }

    /** 仅允许一次开局发放，服务端长期状态仅存SHA-256摘要。 */
    public synchronized Grant issue(PlayerKey key, int slot) {
        Objects.requireNonNull(key);
        if (slot != 1 && slot != 2) throw new IllegalArgumentException("Invalid slot");
        if (entries.containsKey(key) || entries.entrySet().stream().anyMatch(e ->
                e.getKey().roomId().equals(key.roomId()) && e.getValue().slot == slot))
            throw new IllegalStateException("Slot already issued");
        String raw = token();
        entries.put(key, new Entry(slot, digest(raw)));
        return new Grant(slot, raw);
    }

    /** 重复断线回调不延长原30秒期限。 */
    public synchronized boolean markDisconnected(PlayerKey key, long now) {
        Entry e = entries.get(key);
        if (e == null || e.disconnected) return false;
        e.disconnected = true;
        e.disconnectedAt = now;
        return true;
    }

    /** 串行验证和轮换；旧凭据立即失效，不允许抢占在线会话。 */
    public synchronized Result redeem(PlayerKey key, String presented, long now) {
        Entry e = entries.get(key);
        if (e == null || e.digest == null || !validToken(presented) || !MessageDigest.isEqual(e.digest, digest(presented)))
            return new Result(Status.TOKEN_INVALID, null);
        if (!e.disconnected || expired(e, now)) return new Result(Status.INVALID_STATE, null);
        String replacement = token();
        e.digest = digest(replacement);
        e.disconnected = false;
        return new Result(Status.OK, new Grant(e.slot, replacement));
    }

    /** 一次提取本房间本次已到期玩家。调用方统一收集至同Tick，不能直接判负。 */
    public synchronized List<PlayerKey> collectExpired(String roomId, long now) {
        List<PlayerKey> due = new ArrayList<>();
        for (var it = entries.entrySet().iterator(); it.hasNext();) {
            var current = it.next();
            Entry e = current.getValue();
            if (current.getKey().roomId().equals(roomId) && e.disconnected && !e.expiredReported && expired(e, now)) {
                due.add(current.getKey());
                e.expiredReported = true;
                e.digest = null; // 到期立即清除凭据；槽位在终局之前不可重新发放
            }
        }
        return List.copyOf(due);
    }

    /** 比赛结束后删除本房间全部凭据，其他房间不受影响。 */
    public synchronized void invalidateRoom(String roomId) {
        entries.keySet().removeIf(key -> key.roomId().equals(roomId));
    }

    private static boolean expired(Entry e, long now) {
        return now - e.disconnectedAt >= WINDOW_NANOS;
    }
    private String token() {
        byte[] bytes = new byte[32]; // 256位安全随机值，不含可预测玩家信息
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    private static boolean validToken(String raw) {
        if (raw == null || !raw.matches("[A-Za-z0-9_-]{43}")) return false;
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(raw);
            return bytes.length == 32 && Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(raw);
        } catch (IllegalArgumentException e) { return false; }
    }
    private static byte[] digest(String raw) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
