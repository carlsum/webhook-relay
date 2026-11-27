package io.github.carlsum.webhookrelay.deliveries;

import java.time.Instant;

/**
 * One try at sending a webhook.
 *
 * @param statusCode the endpoint's HTTP status, or null if no response arrived
 * @param error why the attempt failed, or null if it succeeded
 * @param responseBody the start of the endpoint's response body
 */
public record DeliveryAttempt(
        int attempt, Integer statusCode, String error, String responseBody, int durationMs, Instant createdAt) {}
