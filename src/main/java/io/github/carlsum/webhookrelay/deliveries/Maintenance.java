package io.github.carlsum.webhookrelay.deliveries;

import io.github.carlsum.ratelimiter.KeyedRateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodic housekeeping. */
@Component
class Maintenance {

    private static final Logger log = LoggerFactory.getLogger(Maintenance.class);

    private final KeyedRateLimiter<String> apiRateLimiter;
    private final DeliveryRepository deliveries;

    Maintenance(KeyedRateLimiter<String> apiRateLimiter, DeliveryRepository deliveries) {
        this.apiRateLimiter = apiRateLimiter;
        this.deliveries = deliveries;
    }

    /** Forgets rate limit state for clients that have fully recovered, so memory stays bounded. */
    @Scheduled(fixedDelayString = "PT1M")
    void evictIdleRateLimits() {
        apiRateLimiter.evictIdle();
    }

    @Scheduled(fixedDelayString = "PT10S")
    void failAbandonedDeliveries() {
        int failed = deliveries.failAbandoned();
        if (failed > 0) {
            log.warn("Marked {} delivery(s) failed whose job stopped without recording a result", failed);
        }
    }
}
