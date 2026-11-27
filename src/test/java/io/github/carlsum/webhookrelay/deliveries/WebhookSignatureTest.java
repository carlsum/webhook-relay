package io.github.carlsum.webhookrelay.deliveries;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class WebhookSignatureTest {

    /** A signing secret in the Standard Webhooks format, built from a readable test-only key. */
    private static final String SECRET = "whsec_"
            + Base64.getEncoder().encodeToString("test-only signing key, not a secret".getBytes(StandardCharsets.UTF_8));

    @Test
    void matchesAnIndependentImplementation() {
        String signature = WebhookSignature.sign(SECRET, "msg_test", 1700000000, "{\"orderId\": 42}");

        // Computed separately with OpenSSL:
        //   printf '%s' 'msg_test.1700000000.{"orderId": 42}' \
        //     | openssl dgst -sha256 -mac HMAC -macopt "hexkey:<hex of the key phrase>" -binary | base64
        assertThat(signature).isEqualTo("v1,gVIIZIuNK9lfT83TH6MOdDSUwvlP3eBNQtL6/tvTa78=");
    }

    @Test
    void changesWhenAnySignedPartChanges() {
        String original = WebhookSignature.sign(SECRET, "msg_1", 1700000000, "{}");

        assertThat(WebhookSignature.sign(SECRET, "msg_2", 1700000000, "{}")).isNotEqualTo(original);
        assertThat(WebhookSignature.sign(SECRET, "msg_1", 1700000001, "{}")).isNotEqualTo(original);
        assertThat(WebhookSignature.sign(SECRET, "msg_1", 1700000000, "{ }")).isNotEqualTo(original);
    }
}
