package com.twinfront.client.settings;

/**
 * Keeps the reconnect token in memory only (SRS V1.4 DR-06: "the reconnect token is kept in client session memory
 * and is never written to the config file"). This class has no serialization and no file access on purpose.
 */
public final class SessionTokenHolder {
    private volatile String token;

    public void set(String token) { this.token = token; }

    public String get() { return token; }

    public boolean hasToken() { return token != null && !token.isBlank(); }

    public void clear() { this.token = null; }

    @Override public String toString() { return "SessionTokenHolder[" + (hasToken() ? "token set" : "empty") + "]"; }
}
