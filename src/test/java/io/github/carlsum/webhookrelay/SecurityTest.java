package io.github.carlsum.webhookrelay;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.carlsum.ratelimiter.KeyedRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class SecurityTest extends IntegrationTest {

    @Autowired
    private KeyedRateLimiter<String> apiRateLimiter;

    @Test
    void requiresAnApiKey() {
        MvcTestResult result = mvc.get().uri("/api/v1/endpoints").exchange();

        assertThat(result)
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .hasHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void rejectsAnUnknownApiKey() {
        MvcTestResult result = mvc.get().uri("/api/v1/endpoints")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-real-key")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void reportsTheRateLimitOnEveryResponse() {
        assertThat(get("/api/v1/endpoints"))
                .hasStatusOk()
                .hasHeader("RateLimit-Limit", "10000")
                .containsHeader("RateLimit-Remaining");
    }

    @Test
    void rejectsAClientOverItsRateLimit() {
        // Use up the whole burst of the client reserved for this test (it refills one request per 200 ms).
        apiRateLimiter.tryAcquire("rate-limit-test", 10_000);

        MvcTestResult result = mvc.get().uri("/api/v1/endpoints")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + RATE_LIMIT_TEST_KEY)
                .exchange();

        assertThat(result)
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .hasHeader("RateLimit-Remaining", "0")
                .hasHeader(HttpHeaders.RETRY_AFTER, "1");
    }

    @Test
    void healthChecksNeedNoApiKey() {
        assertThat(mvc.get().uri("/actuator/health").exchange()).hasStatusOk();
    }
}
