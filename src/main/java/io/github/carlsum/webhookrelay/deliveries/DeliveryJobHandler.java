package io.github.carlsum.webhookrelay.deliveries;

import io.github.carlsum.jobqueue.Job;
import io.github.carlsum.jobqueue.JobHandler;
import io.github.carlsum.webhookrelay.deliveries.DeliveryRepository.DeliveryTarget;
import io.github.carlsum.webhookrelay.deliveries.DeliveryService.DeliveryJob;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Runs one delivery attempt for a job from the job queue. Throwing tells the queue the attempt
 * failed, so it schedules a retry with backoff; returning normally ends the job.
 */
@Component
class DeliveryJobHandler implements JobHandler {

    private static final Logger log = LoggerFactory.getLogger(DeliveryJobHandler.class);

    private final DeliveryRepository deliveries;
    private final WebhookSender sender;
    private final ObjectMapper json;

    DeliveryJobHandler(DeliveryRepository deliveries, WebhookSender sender, ObjectMapper json) {
        this.deliveries = deliveries;
        this.sender = sender;
        this.json = json;
    }

    @Override
    public void handle(Job job) throws DeliveryFailedException {
        UUID deliveryId = json.readValue(job.payload(), DeliveryJob.class).deliveryId();
        Optional<DeliveryTarget> found = deliveries.findTarget(deliveryId);
        if (found.isEmpty()) {
            log.info("Delivery {} no longer exists (its endpoint was deleted); skipping", deliveryId);
            return;
        }
        DeliveryTarget target = found.get();
        if (target.status() != DeliveryStatus.PENDING) {
            return; // already finished by an earlier attempt
        }
        if (!target.endpointEnabled()) {
            deliveries.markFailed(deliveryId, "The endpoint is disabled.");
            return;
        }

        AttemptResult result = sender.send(target);
        DeliveryStatus status = result.succeeded()
                ? DeliveryStatus.SUCCEEDED
                : result.permanent() || job.isLastAttempt() ? DeliveryStatus.FAILED : DeliveryStatus.PENDING;
        deliveries.recordAttempt(deliveryId, result, status);
        if (status == DeliveryStatus.PENDING) {
            throw new DeliveryFailedException(result.error());
        }
    }

    /** An attempt failed in a way worth retrying. */
    static class DeliveryFailedException extends Exception {

        private static final long serialVersionUID = 1L;

        DeliveryFailedException(String message) {
            super(message, null, false, false); // expected, so skip the stack trace
        }
    }
}
