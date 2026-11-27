package io.github.carlsum.webhookrelay.endpoints;

import java.sql.Array;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class EndpointRepository {

    private static final RowMapper<Endpoint> ENDPOINT = (row, rowNumber) -> new Endpoint(
            row.getObject("id", UUID.class),
            row.getString("url"),
            row.getString("description"),
            textList(row.getArray("event_types")),
            row.getBoolean("enabled"),
            row.getString("secret"),
            row.getObject("created_at", OffsetDateTime.class).toInstant());

    private final JdbcClient jdbc;

    public EndpointRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Endpoint create(String url, String description, List<String> eventTypes, String secret) {
        return jdbc.sql("""
                        INSERT INTO endpoints (url, description, event_types, secret)
                        VALUES (:url, :description, CAST(:eventTypes AS text[]), :secret)
                        RETURNING *
                        """)
                .param("url", url)
                .param("description", description)
                .param("eventTypes", eventTypes == null ? null : eventTypes.toArray(String[]::new))
                .param("secret", secret)
                .query(ENDPOINT)
                .single();
    }

    public List<Endpoint> findAll() {
        return jdbc.sql("SELECT * FROM endpoints ORDER BY id DESC").query(ENDPOINT).list();
    }

    public Optional<Endpoint> findById(UUID id) {
        return jdbc.sql("SELECT * FROM endpoints WHERE id = :id").param("id", id).query(ENDPOINT).optional();
    }

    /** Enabled endpoints that receive {@code eventType}. */
    public List<Endpoint> findSubscribers(String eventType) {
        return jdbc.sql("""
                        SELECT * FROM endpoints
                        WHERE enabled AND (event_types IS NULL OR :eventType = ANY (event_types))
                        ORDER BY id
                        """)
                .param("eventType", eventType)
                .query(ENDPOINT)
                .list();
    }

    public Optional<Endpoint> setEnabled(UUID id, boolean enabled) {
        return jdbc.sql("UPDATE endpoints SET enabled = :enabled WHERE id = :id RETURNING *")
                .param("id", id)
                .param("enabled", enabled)
                .query(ENDPOINT)
                .optional();
    }

    /** Deletes an endpoint and, through foreign keys, its deliveries. */
    public boolean delete(UUID id) {
        return jdbc.sql("DELETE FROM endpoints WHERE id = :id").param("id", id).update() == 1;
    }

    public long count() {
        return jdbc.sql("SELECT count(*) FROM endpoints").query(Long.class).single();
    }

    private static List<String> textList(Array array) throws SQLException {
        return array == null ? null : List.of((String[]) array.getArray());
    }
}
