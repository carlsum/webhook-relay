package io.github.carlsum.webhookrelay;

import io.github.carlsum.webhookrelay.web.ApiKeyInterceptor;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Runs the app locally in the dev profile against an embedded PostgreSQL, so there is nothing to
 * install. Start it with {@code mvn spring-boot:test-run}, then open http://localhost:8080 and sign
 * in with the API key printed at startup. The key is new on every run, so none is ever committed,
 * and data is thrown away on exit.
 */
public class DevWebhookRelay {

    public static void main(String[] args) {
        byte[] random = new byte[16];
        new SecureRandom().nextBytes(random);
        String apiKey = "whr_dev_" + HexFormat.of().formatHex(random);

        WebhookRelayApplication.main(new String[] {
            "--spring.profiles.active=dev",
            "--spring.datasource.url=" + TestPostgres.jdbcUrl(),
            "--spring.datasource.username=postgres",
            "--spring.datasource.password=",
            "--relay.api-keys[0].name=dev",
            "--relay.api-keys[0].sha256=" + ApiKeyInterceptor.sha256Hex(apiKey)
        });

        System.out.println();
        System.out.println("  Webhook Relay is running at http://localhost:8080");
        System.out.println("  Dev API key for this run: " + apiKey);
        System.out.println();
    }
}
