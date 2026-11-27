package io.github.carlsum.webhookrelay;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under {@code relay.*} in application.yml.
 *
 * @param apiKeys clients allowed to call the API
 * @param rateLimit how many API requests each client may make
 * @param delivery how webhooks are delivered and retried
 */
@ConfigurationProperties("relay")
public record RelayProperties(List<ApiKey> apiKeys, RateLimitSettings rateLimit, Delivery delivery) {

    public RelayProperties {
        apiKeys = apiKeys == null ? List.of() : List.copyOf(apiKeys);
        Objects.requireNonNull(rateLimit, "relay.rate-limit must be configured");
        Objects.requireNonNull(delivery, "relay.delivery must be configured");
    }

    /**
     * A client allowed to call the API. Only the SHA-256 of its key is configured, so the
     * configuration (and anyone who can read it) never holds a usable key.
     *
     * @param name a label for the client, used for rate limiting and logs
     * @param sha256 the SHA-256 of the key, as hex
     */
    public record ApiKey(String name, String sha256) {}

    /**
     * @param requestsPerSecond sustained requests per second for each client
     * @param burst requests a client may make at once after being idle
     */
    public record RateLimitSettings(long requestsPerSecond, long burst) {}

    /**
     * @param maxAttempts attempts per delivery before it is marked failed
     * @param concurrency deliveries sent at once by this instance
     * @param timeout how long to wait for an endpoint to respond
     * @param pollInterval how often to look for due deliveries when idle
     * @param lease how long an instance may hold a delivery before others retry it; must be
     *     comfortably longer than {@code timeout}
     * @param retryBaseDelay longest wait before the first retry (doubling after each failure)
     * @param retryMaxDelay cap on the wait between retries
     * @param allowLocalDestinations allow http:// and local or private network addresses.
     *     For local development only: in production this would let API clients make the server
     *     send requests into its own network.
     */
    public record Delivery(
            int maxAttempts,
            int concurrency,
            Duration timeout,
            Duration pollInterval,
            Duration lease,
            Duration retryBaseDelay,
            Duration retryMaxDelay,
            boolean allowLocalDestinations) {}
}
