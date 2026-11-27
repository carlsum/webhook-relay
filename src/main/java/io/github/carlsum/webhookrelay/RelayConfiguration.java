package io.github.carlsum.webhookrelay;

import io.github.carlsum.jobqueue.JobQueue;
import io.github.carlsum.jobqueue.RetryPolicy;
import io.github.carlsum.jobqueue.WorkerOptions;
import io.github.carlsum.ratelimiter.KeyedRateLimiter;
import io.github.carlsum.ratelimiter.RateLimit;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class RelayConfiguration {

    @Bean
    JobQueue jobQueue(DataSource dataSource) {
        return new JobQueue(dataSource);
    }

    /** One token bucket per API client. */
    @Bean
    KeyedRateLimiter<String> apiRateLimiter(RelayProperties properties) {
        RelayProperties.RateLimitSettings settings = properties.rateLimit();
        return KeyedRateLimiter.tokenBucket(
                RateLimit.perSecond(settings.requestsPerSecond()).withBurst(settings.burst()));
    }

    @Bean
    WorkerOptions deliveryWorkerOptions(RelayProperties properties) {
        RelayProperties.Delivery delivery = properties.delivery();
        if (delivery.lease().compareTo(delivery.timeout().multipliedBy(2)) < 0) {
            throw new IllegalStateException("relay.delivery.lease must be at least twice relay.delivery.timeout");
        }
        return WorkerOptions.defaults()
                .withConcurrency(delivery.concurrency())
                .withPollInterval(delivery.pollInterval())
                .withLease(delivery.lease())
                .withRetryPolicy(new RetryPolicy(delivery.retryBaseDelay(), delivery.retryMaxDelay()));
    }

    @Bean
    HttpClient webhookHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                // A redirect could point at an address the destination checks would have rejected.
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
