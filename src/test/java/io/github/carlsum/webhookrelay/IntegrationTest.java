package io.github.carlsum.webhookrelay;

import com.jayway.jsonpath.JsonPath;
import io.github.carlsum.webhookrelay.web.ApiKeyInterceptor;
import java.io.UnsupportedEncodingException;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Base class for tests that run the whole application against a real PostgreSQL. Every subclass
 * uses the same configuration, so Spring starts the application once and shares it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {

    /** Placeholder keys that only exist while the tests run. */
    protected static final String API_KEY = "test-api-key";
    protected static final String RATE_LIMIT_TEST_KEY = "rate-limit-test-key";

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", TestPostgres::jdbcUrl);
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        // Hashed here rather than written into the test config, so no key hashes are committed.
        registry.add("relay.api-keys[0].name", () -> "test");
        registry.add("relay.api-keys[0].sha256", () -> ApiKeyInterceptor.sha256Hex(API_KEY));
        registry.add("relay.api-keys[1].name", () -> "rate-limit-test");
        registry.add("relay.api-keys[1].sha256", () -> ApiKeyInterceptor.sha256Hex(RATE_LIMIT_TEST_KEY));
    }

    @Autowired
    protected MockMvcTester mvc;

    @Autowired
    protected JdbcClient jdbc;

    @BeforeEach
    void emptyTheDatabase() {
        jdbc.sql("TRUNCATE delivery_attempts, deliveries, messages, endpoints, job_queue RESTART IDENTITY").update();
    }

    protected MvcTestResult get(String uri) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + API_KEY).exchange();
    }

    protected MvcTestResult post(String uri, String json) {
        return post(uri, json, HttpHeaders.EMPTY);
    }

    protected MvcTestResult post(String uri, String json, HttpHeaders headers) {
        return mvc.post().uri(uri)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_KEY)
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    protected MvcTestResult patch(String uri, String json) {
        return mvc.patch().uri(uri)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    protected MvcTestResult delete(String uri) {
        return mvc.delete().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + API_KEY).exchange();
    }

    /** Reads a value from a JSON response with a JsonPath expression such as {@code $.items[0].id}. */
    protected static <T> T json(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    protected static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
