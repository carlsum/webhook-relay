package io.github.carlsum.webhookrelay.deliveries;

import java.time.Instant;
import java.util.UUID;

/**
 * One message's delivery to one endpoint.
 *
 * @param attempts how many times it has been sent so far
 * @param nextAttemptAt when the next retry is due, if one is scheduled
 */
public record DeliverySummary(
        UUID id,
        UUID messageId,
        UUID endpointId,
        String endpointUrl,
        String eventType,
        DeliveryStatus status,
        int attempts,
        Integer lastStatusCode,
        Instant nextAttemptAt,
        Instant createdAt,
        Instant updatedAt) {}
