package io.github.carlsum.webhookrelay.deliveries;

import io.github.carlsum.webhookrelay.endpoints.EndpointRepository;
import io.github.carlsum.webhookrelay.web.ApiException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class DeliveryController {

    record Stats(long endpoints, Map<String, Long> last24Hours) {}

    private final DeliveryService deliveries;
    private final EndpointRepository endpoints;

    DeliveryController(DeliveryService deliveries, EndpointRepository endpoints) {
        this.deliveries = deliveries;
        this.endpoints = endpoints;
    }

    /** Newest first. Pass the returned {@code nextCursor} as {@code before} for the next page. */
    @GetMapping("/deliveries")
    PageResponse<DeliverySummary> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID before,
            @RequestParam(defaultValue = "25") int limit) {
        if (limit < 1 || limit > 100) {
            throw ApiException.badRequest("limit must be between 1 and 100.");
        }
        DeliveryStatus filter = null;
        if (status != null && !status.isBlank()) {
            try {
                filter = DeliveryStatus.fromValue(status);
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("status must be pending, succeeded or failed.");
            }
        }
        List<DeliverySummary> items = deliveries.find(filter, before, limit);
        String nextCursor = items.size() == limit ? items.getLast().id().toString() : null;
        return new PageResponse<>(items, nextCursor);
    }

    @GetMapping("/deliveries/{id}")
    DeliveryDetail get(@PathVariable UUID id) {
        return deliveries.findDetail(id).orElseThrow(() -> ApiException.notFound("No delivery with ID " + id + "."));
    }

    @PostMapping("/deliveries/{id}/retry")
    ResponseEntity<DeliverySummary> retry(@PathVariable UUID id) {
        return ResponseEntity.accepted().body(deliveries.retry(id));
    }

    @GetMapping("/stats")
    Stats stats() {
        Map<String, Long> last24Hours = new LinkedHashMap<>();
        deliveries.countByStatusSince(Duration.ofHours(24))
                .forEach((status, count) -> last24Hours.put(status.value(), count));
        return new Stats(endpoints.count(), last24Hours);
    }
}
