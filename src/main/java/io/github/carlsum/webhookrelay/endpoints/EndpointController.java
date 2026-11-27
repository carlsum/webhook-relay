package io.github.carlsum.webhookrelay.endpoints;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.carlsum.webhookrelay.messages.MessageService;
import io.github.carlsum.webhookrelay.web.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/endpoints")
class EndpointController {

    record CreateEndpointRequest(
            @NotBlank @Size(max = 2000) String url,
            @Size(max = 500) String description,
            @Size(max = 50)
                    List<@NotNull @Pattern(regexp = MessageService.EVENT_TYPE_PATTERN, message = MessageService.EVENT_TYPE_RULE)
                            String> eventTypes) {}

    record UpdateEndpointRequest(@NotNull Boolean enabled) {}

    /** An endpoint as the API returns it. The signing secret is only included for a single endpoint. */
    record EndpointResponse(
            UUID id,
            String url,
            String description,
            List<String> eventTypes,
            boolean enabled,
            Instant createdAt,
            @JsonInclude(JsonInclude.Include.NON_NULL) String secret) {

        static EndpointResponse of(Endpoint endpoint, boolean withSecret) {
            return new EndpointResponse(
                    endpoint.id(),
                    endpoint.url(),
                    endpoint.description(),
                    endpoint.eventTypes(),
                    endpoint.enabled(),
                    endpoint.createdAt(),
                    withSecret ? endpoint.secret() : null);
        }
    }

    private final EndpointRepository endpoints;
    private final DestinationPolicy destinations;

    EndpointController(EndpointRepository endpoints, DestinationPolicy destinations) {
        this.endpoints = endpoints;
        this.destinations = destinations;
    }

    @PostMapping
    ResponseEntity<EndpointResponse> create(@Valid @RequestBody CreateEndpointRequest request) {
        String url = request.url().trim();
        destinations.checkRegistrable(url);
        List<String> eventTypes = request.eventTypes() == null || request.eventTypes().isEmpty()
                ? null
                : List.copyOf(new LinkedHashSet<>(request.eventTypes()));
        String description = request.description() == null || request.description().isBlank()
                ? null
                : request.description().trim();
        Endpoint endpoint = endpoints.create(url, description, eventTypes, Endpoint.newSecret());
        return ResponseEntity.created(URI.create("/api/v1/endpoints/" + endpoint.id()))
                .body(EndpointResponse.of(endpoint, true));
    }

    @GetMapping
    List<EndpointResponse> list() {
        return endpoints.findAll().stream().map(endpoint -> EndpointResponse.of(endpoint, false)).toList();
    }

    @GetMapping("/{id}")
    EndpointResponse get(@PathVariable UUID id) {
        return endpoints.findById(id)
                .map(endpoint -> EndpointResponse.of(endpoint, true))
                .orElseThrow(() -> notFound(id));
    }

    @PatchMapping("/{id}")
    EndpointResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateEndpointRequest request) {
        return endpoints.setEnabled(id, request.enabled())
                .map(endpoint -> EndpointResponse.of(endpoint, false))
                .orElseThrow(() -> notFound(id));
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable UUID id) {
        if (!endpoints.delete(id)) {
            throw notFound(id);
        }
        return ResponseEntity.noContent().build();
    }

    private static ApiException notFound(UUID id) {
        return ApiException.notFound("No endpoint with ID " + id + ".");
    }
}
