package io.github.carlsum.webhookrelay;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class EndpointApiTest extends IntegrationTest {

    @Test
    void registersAnEndpointWithASigningSecret() {
        MvcTestResult created = post("/api/v1/endpoints", """
                {"url": "https://example.com/webhooks", "description": "Orders",
                 "eventTypes": ["order.created", "order.created", "order.paid"]}""");

        assertThat(created).hasStatus(HttpStatus.CREATED).containsHeader("Location");
        assertThat((String) json(created, "$.secret")).startsWith("whsec_");
        assertThat((Boolean) json(created, "$.enabled")).isTrue();
        List<String> eventTypes = json(created, "$.eventTypes");
        assertThat(eventTypes).containsExactly("order.created", "order.paid");
    }

    @Test
    void onlyShowsTheSecretForASingleEndpoint() {
        String id = json(post("/api/v1/endpoints", "{\"url\": \"https://example.com/webhooks\"}"), "$.id");

        assertThat(body(get("/api/v1/endpoints"))).contains(id).doesNotContain("secret");
        assertThat((String) json(get("/api/v1/endpoints/" + id), "$.secret")).startsWith("whsec_");
    }

    @Test
    void disablesAndDeletesAnEndpoint() {
        String id = json(post("/api/v1/endpoints", "{\"url\": \"https://example.com/webhooks\"}"), "$.id");

        assertThat((Boolean) json(patch("/api/v1/endpoints/" + id, "{\"enabled\": false}"), "$.enabled")).isFalse();
        assertThat(delete("/api/v1/endpoints/" + id)).hasStatus(HttpStatus.NO_CONTENT);

        MvcTestResult missing = get("/api/v1/endpoints/" + id);
        assertThat(missing).hasStatus(HttpStatus.NOT_FOUND);
        assertThat((String) json(missing, "$.detail")).isEqualTo("No endpoint with ID " + id + ".");
    }

    @Test
    void explainsWhichFieldsAreInvalid() {
        MvcTestResult result = post("/api/v1/endpoints", "{\"url\": \"\", \"eventTypes\": [\"not valid!\"]}");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat((String) json(result, "$.errors.url")).isNotBlank();
        assertThat((String) json(result, "$.errors['eventTypes[0]']")).contains("letters, digits");
    }

    @Test
    void rejectsUrlsThatAreNotHttp() {
        MvcTestResult result = post("/api/v1/endpoints", "{\"url\": \"ftp://example.com/webhooks\"}");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat((String) json(result, "$.detail")).isEqualTo("url must use http or https.");
    }

    @Test
    void rejectsAMalformedId() {
        assertThat(get("/api/v1/endpoints/not-a-uuid")).hasStatus(HttpStatus.BAD_REQUEST);
    }
}
