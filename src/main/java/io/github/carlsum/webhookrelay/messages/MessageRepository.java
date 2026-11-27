package io.github.carlsum.webhookrelay.messages;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MessageRepository {

    /** A published event. {@code payload} is JSON text, exactly as it is sent to endpoints. */
    public record StoredMessage(UUID id, String eventType, String payload, Instant createdAt) {}

    /** A message found by idempotency key, and whether it matches the request that reused the key. */
    record KeyedMessage(StoredMessage message, boolean sameRequest) {}

    private static final RowMapper<StoredMessage> MESSAGE = (row, rowNumber) -> new StoredMessage(
            row.getObject("id", UUID.class),
            row.getString("event_type"),
            row.getString("payload"),
            row.getObject("created_at", OffsetDateTime.class).toInstant());

    private final JdbcClient jdbc;

    MessageRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Inserts a message, or returns empty if {@code idempotencyKey} is already taken. */
    Optional<StoredMessage> insert(String eventType, String payloadJson, String idempotencyKey) {
        return jdbc.sql("""
                        INSERT INTO messages (event_type, payload, idempotency_key)
                        VALUES (:eventType, CAST(:payload AS jsonb), :idempotencyKey)
                        ON CONFLICT (idempotency_key) DO NOTHING
                        RETURNING id, event_type, payload::text AS payload, created_at
                        """)
                .param("eventType", eventType)
                .param("payload", payloadJson)
                .param("idempotencyKey", idempotencyKey)
                .query(MESSAGE)
                .optional();
    }

    Optional<KeyedMessage> findByIdempotencyKey(String idempotencyKey, String eventType, String payloadJson) {
        return jdbc.sql("""
                        SELECT id, event_type, payload::text AS payload, created_at,
                               (event_type = :eventType AND payload = CAST(:payload AS jsonb)) AS same_request
                        FROM messages
                        WHERE idempotency_key = :idempotencyKey
                        """)
                .param("idempotencyKey", idempotencyKey)
                .param("eventType", eventType)
                .param("payload", payloadJson)
                .query((row, rowNumber) -> new KeyedMessage(MESSAGE.mapRow(row, rowNumber), row.getBoolean("same_request")))
                .optional();
    }

    Optional<StoredMessage> findById(UUID id) {
        return jdbc.sql("SELECT id, event_type, payload::text AS payload, created_at FROM messages WHERE id = :id")
                .param("id", id)
                .query(MESSAGE)
                .optional();
    }
}
