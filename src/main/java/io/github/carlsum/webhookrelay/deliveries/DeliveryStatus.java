package io.github.carlsum.webhookrelay.deliveries;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

public enum DeliveryStatus {
    /** Waiting for its first or next attempt. */
    PENDING,
    /** The endpoint responded with 2xx. */
    SUCCEEDED,
    /** Every attempt failed, or the destination was rejected. Can be retried by hand. */
    FAILED;

    /** The lowercase name used in the database and the API. */
    @JsonValue
    public String value() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static DeliveryStatus fromValue(String value) {
        for (DeliveryStatus status : values()) {
            if (status.value().equalsIgnoreCase(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown delivery status '" + value + "'.");
    }
}
