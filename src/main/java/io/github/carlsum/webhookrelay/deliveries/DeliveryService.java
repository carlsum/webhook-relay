package io.github.carlsum.webhookrelay.deliveries;

import io.github.carlsum.jobqueue.JobQueue;
import io.github.carlsum.jobqueue.NewJob;
import io.github.carlsum.webhookrelay.RelayProperties;
import io.github.carlsum.webhookrelay.web.ApiException;
import java.sql.Connection;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class DeliveryService {

    /** The job queue that delivery jobs go on. */
    static final String QUEUE = "webhook-deliveries";

    /** A delivery job's payload. */
    record DeliveryJob(UUID deliveryId) {}

    private final DeliveryRepository deliveries;
    private final JobQueue jobQueue;
    private final DataSource dataSource;
    private final ObjectMapper json;
    private final int maxAttempts;

    DeliveryService(
            DeliveryRepository deliveries,
            JobQueue jobQueue,
            DataSource dataSource,
            ObjectMapper json,
            RelayProperties properties) {
        this.deliveries = deliveries;
        this.jobQueue = jobQueue;
        this.dataSource = dataSource;
        this.json = json;
        this.maxAttempts = properties.delivery().maxAttempts();
    }

    /**
     * Creates a delivery and its job inside the caller's transaction, so neither exists unless
     * that transaction commits.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void schedule(UUID messageId, UUID endpointId) {
        UUID deliveryId = deliveries.insert(messageId, endpointId);
        deliveries.attachJob(deliveryId, enqueue(deliveryId));
    }

    /** Sends a finished delivery again, whether it failed or succeeded (a replay). */
    @Transactional
    public DeliverySummary retry(UUID id) {
        DeliveryStatus status = deliveries.lockStatus(id)
                .orElseThrow(() -> ApiException.notFound("No delivery with ID " + id + "."));
        if (status == DeliveryStatus.PENDING) {
            throw ApiException.conflict("Delivery " + id + " is already waiting to be sent.");
        }
        deliveries.markPending(id, enqueue(id));
        return deliveries.findSummary(id).orElseThrow();
    }

    public List<DeliverySummary> find(DeliveryStatus status, UUID before, int limit) {
        return deliveries.find(status, before, limit);
    }

    public List<DeliverySummary> findForMessage(UUID messageId) {
        return deliveries.findForMessage(messageId);
    }

    public Optional<DeliveryDetail> findDetail(UUID id) {
        return deliveries.findDetail(id);
    }

    public int countForMessage(UUID messageId) {
        return deliveries.countForMessage(messageId);
    }

    public Map<DeliveryStatus, Long> countByStatusSince(Duration age) {
        return deliveries.countByStatusSince(age);
    }

    /**
     * Puts a delivery job on the queue using the current transaction's connection: the job
     * queue's transactional enqueue.
     */
    private long enqueue(UUID deliveryId) {
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try {
            String payload = json.writeValueAsString(new DeliveryJob(deliveryId));
            return jobQueue.enqueue(connection, NewJob.of(QUEUE, payload).withMaxAttempts(maxAttempts));
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }
}
