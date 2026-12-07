package fr.Nat0uille.NATWhitelist.Discord;

import java.security.SecureRandom;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LinkCodeManager {

    private static final long EXPIRATION_MILLIS = 10 * 60 * 1000;

    public record PendingLink(UUID uuid, String playerName, long expiresAt) {
    }

    private final Map<String, PendingLink> pendingLinks = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public synchronized String createCode(UUID uuid, String playerName) {
        long now = System.currentTimeMillis();
        pendingLinks.values().removeIf(pending -> pending.expiresAt() < now || pending.uuid().equals(uuid));

        String code;
        do {
            code = String.format("%06d", random.nextInt(1_000_000));
        } while (pendingLinks.containsKey(code));

        pendingLinks.put(code, new PendingLink(uuid, playerName, now + EXPIRATION_MILLIS));
        return code;
    }

    public PendingLink consume(String code) {
        PendingLink pending = pendingLinks.remove(code.trim());
        if (pending == null || pending.expiresAt() < System.currentTimeMillis()) {
            return null;
        }
        return pending;
    }
}
