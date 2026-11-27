package io.github.carlsum.webhookrelay.messages;

import io.github.carlsum.webhookrelay.deliveries.DeliveryService;
import io.github.carlsum.webhookrelay.endpoints.Endpoint;
import io.github.carlsum.webhookrelay.endpoints.EndpointRepository;
import io.github.carlsum.webhookrelay.messages.MessageRepository.KeyedMessage;
import io.github.carlsum.webhookrelay.messages.MessageRepository.StoredMessage;
import io.github.carlsum.webhookrelay.web.ApiException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MessageService {

    public static final String EVENT_TYPE_PATTERN = "[A-Za-z0-9._-]{1,100}";
    public static final String EVENT_TYPE_RULE = "must be 1 to 100 letters, digits, '.', '_' or '-'";

    /**
     * @param deliveryCount how many endpoints the message is being delivered to
     * @param replayed true if the idempotency key had been used before, so nothing new was created
     */
    public record PublishResult(StoredMessage message, int deliveryCount, boolean replayed) {}

    private final MessageRepository messages;
    private final EndpointRepository endpoints;
    private final DeliveryService deliveries;

    MessageService(MessageRepository messages, EndpointRepository endpoints, DeliveryService deliveries) {
        this.messages = messages;
        this.endpoints = endpoints;
        this.deliveries = deliveries;
    }

    /**
     * Stores a message and schedules a delivery to every subscribed endpoint, all in one
     * transaction. The deliveries' jobs are on the job queue in the same database, so either the
     * message, its deliveries and their jobs all exist, or none do.
     */
    @Transactional
    public PublishResult publish(String eventType, String payloadJson, String idempotencyKey) {
        Optional<StoredMessage> inserted = messages.insert(eventType, payloadJson, idempotencyKey);
        if (inserted.isEmpty()) {
            // The idempotency key was used before. Return what that request created, as long as
            // this really is the same request being retried.
            KeyedMessage existing = messages.findByIdempotencyKey(idempotencyKey, eventType, payloadJson).orElseThrow();
            if (!existing.sameRequest()) {
                throw ApiException.conflict("This Idempotency-Key was already used for a different message.");
            }
            UUID id = existing.message().id();
            return new PublishResult(existing.message(), deliveries.countForMessage(id), true);
        }
        StoredMessage message = inserted.get();
        List<Endpoint> subscribers = endpoints.findSubscribers(eventType);
        for (Endpoint endpoint : subscribers) {
            deliveries.schedule(message.id(), endpoint.id());
        }
        return new PublishResult(message, subscribers.size(), false);
    }

    public Optional<StoredMessage> find(UUID id) {
        return messages.findById(id);
    }
}
