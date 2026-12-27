package com.twinfront.frontend.network;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 双向心跳的独立状态；计时只使用单调时钟。构造后应在握手成功时重新计时。 */
public final class HeartbeatState {
    public static final long INTERVAL_NANOS = Duration.ofSeconds(5).toNanos();
    public static final long TIMEOUT_NANOS = Duration.ofSeconds(15).toNanos();
    private static final int MAX_PEER_PINGS = 16384;
    private final Map<String, Long> outstanding = new HashMap<>();
    private final Set<String> peerPings = new HashSet<>();
    private long lastValid;
    private long lastSent;

    public HeartbeatState(long now) { lastValid = lastSent = now; }

    public synchronized boolean expired(long now) {
        return now - lastValid >= TIMEOUT_NANOS;
    }

    /** 每5秒发送一次不可预测的请求ID；避免旧PONG刷新连接。 */
    public synchronized String nextPing(long now) {
        if (expired(now) || now - lastSent < INTERVAL_NANOS) return null;
        outstanding.entrySet().removeIf(e -> now - e.getValue() >= TIMEOUT_NANOS);
        String id = "hb-" + UUID.randomUUID();
        outstanding.put(id, now);
        lastSent = now;
        return id;
    }

    /** 新合法PING更新心跳；重播只允许重新回执，不续期。 */
    public synchronized boolean receivePing(String id, long now) {
        if (expired(now) || id == null || id.isBlank() || id.length() > 64) return false;
        if (peerPings.contains(id)) return true;
        if (peerPings.size() >= MAX_PEER_PINGS) return false;
        peerPings.add(id);
        lastValid = now;
        return true;
    }

    /** 仅匹配本方向仍未过期的请求，且只能确认一次。 */
    public synchronized boolean receivePong(String id, long now) {
        if (expired(now)) return false;
        Long sent = outstanding.remove(id);
        if (sent == null || now - sent >= TIMEOUT_NANOS) return false;
        lastValid = now;
        return true;
    }
}
