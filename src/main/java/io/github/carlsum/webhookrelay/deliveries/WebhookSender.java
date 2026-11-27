package io.github.carlsum.webhookrelay.deliveries;

import io.github.carlsum.webhookrelay.RelayProperties;
import io.github.carlsum.webhookrelay.deliveries.DeliveryRepository.DeliveryTarget;
import io.github.carlsum.webhookrelay.endpoints.DestinationPolicy;
import io.github.carlsum.webhookrelay.endpoints.DestinationPolicy.DestinationRejectedException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import org.springframework.stereotype.Component;

/** Sends one signed webhook and reports what happened. Never throws for delivery problems. */
@Component
class WebhookSender {

    /** Only the start of a response body is kept, so a huge response can't fill the database. */
    private static final int MAX_RESPONSE_BYTES = 2_048;

    private final HttpClient http;
    private final DestinationPolicy destinations;
    private final Clock clock;
    private final Duration timeout;

    WebhookSender(HttpClient webhookHttpClient, DestinationPolicy destinations, Clock clock, RelayProperties properties) {
        this.http = webhookHttpClient;
        this.destinations = destinations;
        this.clock = clock;
        this.timeout = properties.delivery().timeout();
    }

    AttemptResult send(DeliveryTarget target) {
        long started = System.nanoTime();
        try {
            URI uri = URI.create(target.url());
            destinations.checkDeliverable(uri);
            // The message ID is the same for every attempt and every endpoint, so receivers can
            // use it to ignore duplicates.
            String webhookId = target.messageId().toString();
            long timestamp = clock.instant().getEpochSecond();
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "webhook-relay")
                    .header("webhook-id", webhookId)
                    .header("webhook-timestamp", Long.toString(timestamp))
                    .header("webhook-signature", WebhookSignature.sign(target.secret(), webhookId, timestamp, target.payload()))
                    .POST(HttpRequest.BodyPublishers.ofString(target.payload(), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            String body = readStart(response.body());
            return AttemptResult.response(response.statusCode(), body, elapsedMillis(started));
        } catch (DestinationRejectedException e) {
            return AttemptResult.error(e.getMessage(), true, elapsedMillis(started));
        } catch (IllegalArgumentException e) {
            return AttemptResult.error("The endpoint URL is invalid: " + e.getMessage(), true, elapsedMillis(started));
        } catch (HttpTimeoutException e) {
            return AttemptResult.error("No response within " + timeout.toSeconds() + "s.", false, elapsedMillis(started));
        } catch (IOException e) {
            String error = e.getMessage() == null
                    ? e.getClass().getSimpleName()
                    : e.getClass().getSimpleName() + ": " + e.getMessage();
            return AttemptResult.error(error, false, elapsedMillis(started));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return AttemptResult.error("Interrupted while sending.", false, elapsedMillis(started));
        }
    }

    private static String readStart(InputStream body) throws IOException {
        try (body) {
            return new String(body.readNBytes(MAX_RESPONSE_BYTES), StandardCharsets.UTF_8);
        }
    }

    private static int elapsedMillis(long startedNanos) {
        return (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - startedNanos) / 1_000_000);
    }
}
