package io.github.carlsum.webhookrelay.dev;

import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * A webhook receiver for trying the app locally (dev profile only). It rejects a share of
 * requests at random, so retries and backoff can be watched in the dashboard.
 */
@RestController
@Profile("dev")
class DevReceiverController {

    private static final Logger log = LoggerFactory.getLogger(DevReceiverController.class);

    @PostMapping("/dev/receiver")
    ResponseEntity<String> receive(
            @RequestHeader("webhook-id") String webhookId,
            @RequestParam(defaultValue = "0.3") double failRate,
            @RequestBody String body) {
        if (ThreadLocalRandom.current().nextDouble() < failRate) {
            log.info("Dev receiver: simulating a failure for webhook {}", webhookId);
            return ResponseEntity.status(503).body("Simulated outage");
        }
        log.info("Dev receiver: accepted webhook {} {}", webhookId, body);
        return ResponseEntity.ok("Received");
    }
}
