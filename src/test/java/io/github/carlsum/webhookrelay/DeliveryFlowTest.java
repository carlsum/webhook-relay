package io.github.carlsum.webhookrelay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.carlsum.webhookrelay.deliveries.WebhookSignature;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** End to end: publish through the API, deliver over real HTTP to a test receiver. */
class DeliveryFlowTest extends IntegrationTest {

    private TestReceiver receiver;

    @BeforeEach
    void startReceiver() throws IOException {
        receiver = new TestReceiver();
    }

    @AfterEach
    void stopReceiver() {
        receiver.close();
    }

    @Test
    void deliversASignedWebhook() {
        String secret = json(createEndpoint(receiver.url()), "$.secret");

        MvcTestResult published = publish("order.created", null);

        assertThat(published).hasStatus(HttpStatus.ACCEPTED);
        assertThat((Integer) json(published, "$.deliveryCount")).isEqualTo(1);
        String messageId = json(published, "$.id");
        await().until(() -> receiver.requests().size() == 1);
        TestReceiver.Request request = receiver.requests().getFirst();
        assertThat(request.body()).isEqualTo("{\"orderId\": 42}");
        assertThat(request.header("webhook-id")).isEqualTo(messageId);
        long timestamp = Long.parseLong(request.header("webhook-timestamp"));
        assertThat(request.header("webhook-signature"))
                .isEqualTo(WebhookSignature.sign(secret, messageId, timestamp, request.body()));
        await().until(() -> "succeeded".equals(onlyDeliveryStatus()));
    }

    @Test
    void retriesUntilTheEndpointAccepts() {
        receiver.respondWith(500, 503); // then 200
        createEndpoint(receiver.url());

        publish("order.created", null);

        await().until(() -> "succeeded".equals(onlyDeliveryStatus()));
        MvcTestResult delivery = get("/api/v1/deliveries/" + onlyDeliveryId());
        assertThat((Integer) json(delivery, "$.attempts")).isEqualTo(3);
        List<Integer> statusCodes = json(delivery, "$.attemptHistory[*].statusCode");
        assertThat(statusCodes).containsExactly(500, 503, 200);
        assertThat((Integer) json(delivery, "$.payload.orderId")).isEqualTo(42);
    }

    @Test
    void failsAfterTheLastAttemptAndCanBeSentAgain() {
        receiver.alwaysRespond(500);
        createEndpoint(receiver.url());
        publish("order.created", null);

        await().until(() -> "failed".equals(onlyDeliveryStatus()));
        String id = onlyDeliveryId();
        assertThat((Integer) json(get("/api/v1/deliveries/" + id), "$.attempts")).isEqualTo(3);

        receiver.alwaysRespond(200);
        assertThat(post("/api/v1/deliveries/" + id + "/retry", "")).hasStatus(HttpStatus.ACCEPTED);

        await().until(() -> "succeeded".equals(onlyDeliveryStatus()));
        assertThat((Integer) json(get("/api/v1/deliveries/" + id), "$.attempts")).isEqualTo(4);
    }

    @Test
    void retryingADeliveryThatIsStillPendingIsAConflict() {
        UUID endpointId = UUID.fromString(json(createEndpoint(receiver.url()), "$.id"));
        // A pending delivery inserted directly, with no job, so the worker leaves it alone.
        UUID messageId = jdbc.sql("INSERT INTO messages (event_type, payload) VALUES ('order.created', '{}') RETURNING id")
                .query((row, rowNumber) -> row.getObject("id", UUID.class))
                .single();
        UUID deliveryId = jdbc.sql("INSERT INTO deliveries (message_id, endpoint_id) VALUES (:messageId, :endpointId) RETURNING id")
                .param("messageId", messageId)
                .param("endpointId", endpointId)
                .query((row, rowNumber) -> row.getObject("id", UUID.class))
                .single();

        assertThat(post("/api/v1/deliveries/" + deliveryId + "/retry", "")).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void onlyDeliversEventTypesTheEndpointSubscribedTo() {
        post("/api/v1/endpoints", "{\"url\": \"" + receiver.url() + "\", \"eventTypes\": [\"invoice.paid\"]}");

        assertThat((Integer) json(publish("order.created", null), "$.deliveryCount")).isZero();
        assertThat((Integer) json(publish("invoice.paid", null), "$.deliveryCount")).isEqualTo(1);
    }

    @Test
    void anIdempotencyKeyMakesRetriedPublishesSafe() {
        createEndpoint(receiver.url());

        MvcTestResult first = publish("order.created", "order-42-created");
        MvcTestResult second = publish("order.created", "order-42-created");

        assertThat(first).hasStatus(HttpStatus.ACCEPTED);
        assertThat(second).hasStatus(HttpStatus.OK).hasHeader("Idempotent-Replayed", "true");
        assertThat((String) json(second, "$.id")).isEqualTo(json(first, "$.id"));
        assertThat(jdbc.sql("SELECT count(*) FROM deliveries").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void reusingAnIdempotencyKeyForADifferentMessageIsAConflict() {
        publish("order.created", "order-42-created");

        assertThat(publish("order.cancelled", "order-42-created")).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void rejectsAPayloadThatIsNotAnObject() {
        MvcTestResult result = post("/api/v1/messages", "{\"eventType\": \"order.created\", \"payload\": [1, 2]}");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat((String) json(result, "$.detail")).isEqualTo("payload must be a JSON object.");
    }

    private MvcTestResult createEndpoint(String url) {
        return post("/api/v1/endpoints", "{\"url\": \"" + url + "\"}");
    }

    private MvcTestResult publish(String eventType, String idempotencyKey) {
        HttpHeaders headers = new HttpHeaders();
        if (idempotencyKey != null) {
            headers.set("Idempotency-Key", idempotencyKey);
        }
        return post("/api/v1/messages", "{\"eventType\": \"" + eventType + "\", \"payload\": {\"orderId\": 42}}", headers);
    }

    private String onlyDeliveryId() {
        return json(get("/api/v1/deliveries"), "$.items[0].id");
    }

    private String onlyDeliveryStatus() {
        return json(get("/api/v1/deliveries"), "$.items[0].status");
    }
}
