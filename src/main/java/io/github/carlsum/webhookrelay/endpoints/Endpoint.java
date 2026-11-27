package io.github.carlsum.webhookrelay.endpoints;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * A URL that receives webhooks.
 *
 * @param eventTypes the event types it receives, or null for all
 * @param secret the key its webhooks are signed with, in the Standard Webhooks format
 *     ({@code whsec_} followed by base64)
 */
public record Endpoint(
        UUID id, String url, String description, List<String> eventTypes, boolean enabled, String secret, Instant createdAt) {

    private static final SecureRandom RANDOM = new SecureRandom();

    /** A new random signing secret. */
    public static String newSecret() {
        byte[] key = new byte[32];
        RANDOM.nextBytes(key);
        return "whsec_" + Base64.getEncoder().encodeToString(key);
    }
}
