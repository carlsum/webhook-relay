package io.github.carlsum.webhookrelay.dev;

import io.github.carlsum.webhookrelay.endpoints.Endpoint;
import io.github.carlsum.webhookrelay.endpoints.EndpointRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** In the dev profile, registers the flaky dev receiver as an endpoint so there is something to send to. */
@Component
@Profile("dev")
class DevDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private final EndpointRepository endpoints;
    private final Environment environment;

    DevDataSeeder(EndpointRepository endpoints, Environment environment) {
        this.endpoints = endpoints;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (endpoints.count() > 0) {
            return;
        }
        String port = environment.getProperty("local.server.port", "8080");
        String url = "http://localhost:" + port + "/dev/receiver?failRate=0.3";
        endpoints.create(url, "Demo receiver that fails 30% of requests", null, Endpoint.newSecret());
        log.info("Dev mode: registered the demo receiver {} as an endpoint", url);
    }
}
