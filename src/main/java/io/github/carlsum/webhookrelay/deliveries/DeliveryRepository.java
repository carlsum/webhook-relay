package io.github.carlsum.webhookrelay.deliveries;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class DeliveryRepository {

    /** What the job handler needs to send one delivery. */
    record DeliveryTarget(
            UUID deliveryId,
            DeliveryStatus status,
            UUID messageId,
            String payload,
            String url,
            String secret,
            boolean endpointEnabled) {}

    // next_attempt_at comes from the job queue's own table: when the delivery's job is due again.
    private static final String SUMMARY_COLUMNS = """
            d.id, d.message_id, d.endpoint_id, e.url AS endpoint_url, m.event_type, d.status,
            d.attempts, d.last_status_code, d.last_error, d.created_at, d.updated_at,
            CASE WHEN j.status = 'queued' THEN j.run_at END AS next_attempt_at
            """;

    private static final String SUMMARY_FROM = """
            FROM deliveries d
            JOIN endpoints e ON e.id = d.endpoint_id
            JOIN messages m ON m.id = d.message_id
            LEFT JOIN job_queue j ON j.id = d.job_id
            """;

    private static final String SUMMARY_SELECT = "SELECT " + SUMMARY_COLUMNS + SUMMARY_FROM;

    private static final RowMapper<DeliverySummary> SUMMARY = (row, rowNumber) -> new DeliverySummary(
            row.getObject("id", UUID.class),
            row.getObject("message_id", UUID.class),
            row.getObject("endpoint_id", UUID.class),
            row.getString("endpoint_url"),
            row.getString("event_type"),
            DeliveryStatus.fromValue(row.getString("status")),
            row.getInt("attempts"),
            row.getObject("last_status_code", Integer.class),
            instant(row, "next_attempt_at"),
            instant(row, "created_at"),
            instant(row, "updated_at"));

    private static final RowMapper<DeliveryAttempt> ATTEMPT = (row, rowNumber) -> new DeliveryAttempt(
            row.getInt("attempt"),
            row.getObject("status_code", Integer.class),
            row.getString("error"),
            row.getString("response_body"),
            row.getInt("duration_ms"),
            instant(row, "created_at"));

    private final JdbcClient jdbc;

    DeliveryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    UUID insert(UUID messageId, UUID endpointId) {
        return jdbc.sql("INSERT INTO deliveries (message_id, endpoint_id) VALUES (:messageId, :endpointId) RETURNING id")
                .param("messageId", messageId)
                .param("endpointId", endpointId)
                .query((row, rowNumber) -> row.getObject("id", UUID.class))
                .single();
    }

    void attachJob(UUID id, long jobId) {
        jdbc.sql("UPDATE deliveries SET job_id = :jobId WHERE id = :id").param("id", id).param("jobId", jobId).update();
    }

    /** Locks a delivery's row until the transaction ends and returns its status. */
    Optional<DeliveryStatus> lockStatus(UUID id) {
        return jdbc.sql("SELECT status FROM deliveries WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query((row, rowNumber) -> DeliveryStatus.fromValue(row.getString("status")))
                .optional();
    }

    void markPending(UUID id, long jobId) {
        jdbc.sql("UPDATE deliveries SET status = 'pending', job_id = :jobId, updated_at = now() WHERE id = :id")
                .param("id", id)
                .param("jobId", jobId)
                .update();
    }

    /** Newest first, optionally filtered by status, starting after the {@code before} cursor. */
    List<DeliverySummary> find(DeliveryStatus status, UUID before, int limit) {
        StringBuilder sql = new StringBuilder(SUMMARY_SELECT).append(" WHERE true");
        Map<String, Object> params = new HashMap<>();
        if (status != null) {
            sql.append(" AND d.status = :status");
            params.put("status", status.value());
        }
        if (before != null) {
            // IDs are UUIDv7, which sort by creation time, so the ID doubles as a stable cursor.
            sql.append(" AND d.id < :before");
            params.put("before", before);
        }
        sql.append(" ORDER BY d.id DESC LIMIT :limit");
        params.put("limit", limit);
        return jdbc.sql(sql.toString()).params(params).query(SUMMARY).list();
    }

    List<DeliverySummary> findForMessage(UUID messageId) {
        return jdbc.sql(SUMMARY_SELECT + " WHERE d.message_id = :messageId ORDER BY d.id")
                .param("messageId", messageId)
                .query(SUMMARY)
                .list();
    }

    Optional<DeliverySummary> findSummary(UUID id) {
        return jdbc.sql(SUMMARY_SELECT + " WHERE d.id = :id").param("id", id).query(SUMMARY).optional();
    }

    Optional<DeliveryDetail> findDetail(UUID id) {
        return jdbc.sql("SELECT m.payload::text AS payload, " + SUMMARY_COLUMNS + SUMMARY_FROM + " WHERE d.id = :id")
                .param("id", id)
                .query((row, rowNumber) -> new DeliveryDetail(
                        SUMMARY.mapRow(row, rowNumber), row.getString("last_error"), row.getString("payload"), List.of()))
                .optional()
                .map(detail -> new DeliveryDetail(detail.summary(), detail.lastError(), detail.payload(), findAttempts(id)));
    }

    List<DeliveryAttempt> findAttempts(UUID deliveryId) {
        return jdbc.sql("SELECT * FROM delivery_attempts WHERE delivery_id = :id ORDER BY attempt")
                .param("id", deliveryId)
                .query(ATTEMPT)
                .list();
    }

    Optional<DeliveryTarget> findTarget(UUID id) {
        return jdbc.sql("""
                        SELECT d.id, d.status, d.message_id, m.payload::text AS payload, e.url, e.secret, e.enabled
                        FROM deliveries d
                        JOIN messages m ON m.id = d.message_id
                        JOIN endpoints e ON e.id = d.endpoint_id
                        WHERE d.id = :id
                        """)
                .param("id", id)
                .query((row, rowNumber) -> new DeliveryTarget(
                        row.getObject("id", UUID.class),
                        DeliveryStatus.fromValue(row.getString("status")),
                        row.getObject("message_id", UUID.class),
                        row.getString("payload"),
                        row.getString("url"),
                        row.getString("secret"),
                        row.getBoolean("enabled")))
                .optional();
    }

    /** Records an attempt and updates the delivery, in one statement so the two always agree. */
    void recordAttempt(UUID id, AttemptResult result, DeliveryStatus newStatus) {
        jdbc.sql("""
                        WITH delivery AS (
                            UPDATE deliveries
                            SET attempts = attempts + 1, status = :status, last_status_code = :statusCode,
                                last_error = :error, updated_at = now()
                            WHERE id = :id
                            RETURNING id, attempts
                        )
                        INSERT INTO delivery_attempts (delivery_id, attempt, status_code, error, response_body, duration_ms)
                        SELECT id, attempts, CAST(:statusCode AS integer), CAST(:error AS text),
                               CAST(:responseBody AS text), CAST(:durationMs AS integer)
                        FROM delivery
                        """)
                .param("id", id)
                .param("status", newStatus.value())
                .param("statusCode", result.statusCode())
                .param("error", result.error())
                .param("responseBody", result.responseBody())
                .param("durationMs", result.durationMs())
                .update();
    }

    void markFailed(UUID id, String error) {
        jdbc.sql("""
                        UPDATE deliveries SET status = 'failed', last_error = :error, updated_at = now()
                        WHERE id = :id AND status = 'pending'
                        """)
                .param("id", id)
                .param("error", error)
                .update();
    }

    /**
     * Marks deliveries failed whose job the queue gave up on without the handler recording it:
     * the job's last attempt ended in a crash or an expired lease instead of a normal failure.
     */
    int failAbandoned() {
        return jdbc.sql("""
                        UPDATE deliveries d
                        SET status = 'failed', updated_at = now(),
                            last_error = coalesce(d.last_error, 'The delivery job stopped: ' || j.last_error)
                        FROM job_queue j
                        WHERE j.id = d.job_id AND d.status = 'pending' AND j.status = 'dead'
                        """)
                .update();
    }

    int countForMessage(UUID messageId) {
        return jdbc.sql("SELECT count(*) FROM deliveries WHERE message_id = :messageId")
                .param("messageId", messageId)
                .query(Integer.class)
                .single();
    }

    Map<DeliveryStatus, Long> countByStatusSince(Duration age) {
        Map<DeliveryStatus, Long> counts = new EnumMap<>(DeliveryStatus.class);
        for (DeliveryStatus status : DeliveryStatus.values()) {
            counts.put(status, 0L);
        }
        jdbc.sql("""
                        SELECT status, count(*) AS total FROM deliveries
                        WHERE created_at > now() - make_interval(secs => :seconds)
                        GROUP BY status
                        """)
                .param("seconds", (double) age.toSeconds())
                .query((ResultSet row) -> {
                    counts.put(DeliveryStatus.fromValue(row.getString("status")), row.getLong("total"));
                });
        return counts;
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
