package io.github.carlsum.webhookrelay.web;

import io.github.carlsum.webhookrelay.RelayProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Requires {@code Authorization: Bearer <key>} on API requests.
 *
 * <p>Keys are configured only as SHA-256 hashes. The presented key is hashed and looked up, so no
 * plain key is ever stored, and the lookup's timing reveals nothing about how much of a guessed
 * key was right.
 */
@Component
public class ApiKeyInterceptor implements HandlerInterceptor {

    /** Request attribute holding the name of the authenticated client. */
    public static final String CLIENT_ATTRIBUTE = ApiKeyInterceptor.class.getName() + ".client";

    private static final String BEARER = "Bearer ";

    private final Map<String, String> clientsByKeyHash;

    ApiKeyInterceptor(RelayProperties properties) {
        Map<String, String> clients = new HashMap<>();
        for (RelayProperties.ApiKey key : properties.apiKeys()) {
            clients.put(key.sha256().toLowerCase(Locale.ROOT), key.name());
        }
        this.clientsByKeyHash = Map.copyOf(clients);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            throw ApiException.unauthorized();
        }
        String client = clientsByKeyHash.get(sha256Hex(header.substring(BEARER.length()).trim()));
        if (client == null) {
            throw ApiException.unauthorized();
        }
        request.setAttribute(CLIENT_ATTRIBUTE, client);
        return true;
    }

    /** The SHA-256 of an API key as hex: the value to configure in {@code relay.api-keys[].sha256}. */
    public static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
