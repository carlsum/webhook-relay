package io.github.carlsum.webhookrelay.endpoints;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.carlsum.webhookrelay.endpoints.DestinationPolicy.DestinationRejectedException;
import io.github.carlsum.webhookrelay.web.ApiException;
import java.net.InetAddress;
import java.net.URI;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class DestinationPolicyTest {

    private final DestinationPolicy production = new DestinationPolicy(false);
    private final DestinationPolicy development = new DestinationPolicy(true);

    @ParameterizedTest
    @ValueSource(strings = {
        "https://localhost/webhooks",
        "https://api.localhost/webhooks",
        "https://127.0.0.1/webhooks",
        "https://10.0.0.5/webhooks",
        "https://192.168.1.20/webhooks",
        "https://169.254.169.254/latest/meta-data", // cloud metadata service
        "https://100.64.0.1/webhooks",
        "https://0.0.0.0/webhooks",
        "https://[::1]/webhooks",
        "https://[fd00::1]/webhooks"
    })
    void rejectsLocalAndPrivateAddresses(String url) {
        assertThatThrownBy(() -> production.checkRegistrable(url))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("local or private");
    }

    @Test
    void requiresHttpsInProduction() {
        assertThatThrownBy(() -> production.checkRegistrable("http://example.com/webhooks"))
                .hasMessage("url must use https.");
    }

    @Test
    void rejectsCredentialsInTheUrl() {
        assertThatThrownBy(() -> production.checkRegistrable("https://user:pass@example.com/webhooks"))
                .hasMessageContaining("user name or password");
    }

    @Test
    void acceptsPublicHttpsUrls() {
        assertThatNoException().isThrownBy(() -> production.checkRegistrable("https://example.com/webhooks"));
        assertThatNoException().isThrownBy(() -> production.checkRegistrable("https://93.184.215.14/webhooks"));
    }

    @Test
    void developmentAllowsLocalHttp() {
        assertThatNoException().isThrownBy(() -> development.checkRegistrable("http://localhost:8080/dev/receiver"));
    }

    @Test
    void rechecksTheResolvedAddressBeforeSending() {
        // A host name that passed registration could resolve to a private address later.
        assertThatThrownBy(() -> production.checkDeliverable(URI.create("https://localhost/webhooks")))
                .isInstanceOf(DestinationRejectedException.class);
    }

    @Test
    void classifiesAddresses() throws Exception {
        assertThat(DestinationPolicy.isLocal(InetAddress.getByName("8.8.8.8"))).isFalse();
        assertThat(DestinationPolicy.isLocal(InetAddress.getByName("2606:4700::1111"))).isFalse();
        assertThat(DestinationPolicy.isLocal(InetAddress.getByName("172.16.0.1"))).isTrue();
        assertThat(DestinationPolicy.isLocal(InetAddress.getByName("fe80::1"))).isTrue();
    }
}
