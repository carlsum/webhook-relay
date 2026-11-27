package io.github.carlsum.webhookrelay.messages;

import com.fasterxml.jackson.annotation.JsonRawValue;
import io.github.carlsum.webhookrelay.deliveries.DeliveryService;
import io.github.carlsum.webhookrelay.deliveries.DeliverySummary;
import io.github.carlsum.webhookrelay.messages.MessageService.PublishResult;
import io.github.carlsum.webhookrelay.web.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/messages")
class MessageController {

    record PublishRequest(
            @NotBlank @Pattern(regexp = MessageService.EVENT_TYPE_PATTERN, message = MessageService.EVENT_TYPE_RULE)
                    String eventType,
            @NotNull JsonNode payload) {}

    record PublishedMessage(UUID id, String eventType, Instant createdAt, int deliveryCount) {}

    record MessageDetail(
            UUID id, String eventType, @JsonRawValue String payload, Instant createdAt, List<DeliverySummary> deliveries) {}

    private final MessageService messages;
    private final DeliveryService deliveries;

    MessageController(MessageService messages, DeliveryService deliveries) {
        this.messages = messages;
        this.deliveries = deliveries;
    }

    /**
     * Publishes an event to every subscribed endpoint. Returns 202 because delivery happens later.
     * With an {@code Idempotency-Key} header, retrying the same request (after a timeout, say)
     * returns the original message with 200 instead of sending the event twice.
     */
    @PostMapping
    ResponseEntity<PublishedMessage> publish(
            @Valid @RequestBody PublishRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
        if (!request.payload().isObject()) {
            throw ApiException.badRequest("payload must be a JSON object.");
        }
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > 255)) {
            throw ApiException.badRequest("Idempotency-Key must be 1 to 255 characters.");
        }
        PublishResult result = messages.publish(request.eventType(), request.payload().toString(), idempotencyKey);
        PublishedMessage body = new PublishedMessage(
                result.message().id(), result.message().eventType(), result.message().createdAt(), result.deliveryCount());
        if (result.replayed()) {
            return ResponseEntity.ok().header("Idempotent-Replayed", "true").body(body);
        }
        return ResponseEntity.accepted().location(URI.create("/api/v1/messages/" + body.id())).body(body);
    }

    @GetMapping("/{id}")
    MessageDetail get(@PathVariable UUID id) {
        return messages.find(id)
                .map(message -> new MessageDetail(
                        message.id(),
                        message.eventType(),
                        message.payload(),
                        message.createdAt(),
                        deliveries.findForMessage(id)))
                .orElseThrow(() -> ApiException.notFound("No message with ID " + id + "."));
    }
}
