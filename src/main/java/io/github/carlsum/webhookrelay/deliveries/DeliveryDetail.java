package io.github.carlsum.webhookrelay.deliveries;

import com.fasterxml.jackson.annotation.JsonRawValue;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.List;

/** A delivery with its payload and every attempt, for the delivery detail view. */
public record DeliveryDetail(
        @JsonUnwrapped DeliverySummary summary,
        String lastError,
        @JsonRawValue String payload,
        List<DeliveryAttempt> attemptHistory) {}
