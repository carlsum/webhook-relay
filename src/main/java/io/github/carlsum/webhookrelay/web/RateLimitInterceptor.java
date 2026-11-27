package io.github.carlsum.webhookrelay.web;

import io.github.carlsum.ratelimiter.KeyedRateLimiter;
import io.github.carlsum.ratelimiter.RateLimitDecision;
import io.github.carlsum.webhookrelay.RelayProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Rate limits each API client separately, with a token bucket from the rate-limiter library.
 * Runs after {@link ApiKeyInterceptor}, so the client is already known. Every response reports
 * the client's remaining requests; a 429 also says when to retry.
 */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final KeyedRateLimiter<String> limiter;
    private final String limit;

    RateLimitInterceptor(KeyedRateLimiter<String> apiRateLimiter, RelayProperties properties) {
        this.limiter = apiRateLimiter;
        this.limit = Long.toString(properties.rateLimit().burst());
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String client = (String) request.getAttribute(ApiKeyInterceptor.CLIENT_ATTRIBUTE);
        RateLimitDecision decision = limiter.tryAcquire(client);
        response.setHeader("RateLimit-Limit", limit);
        response.setHeader("RateLimit-Remaining", Long.toString(decision.remaining()));
        if (!decision.allowed()) {
            throw ApiException.tooManyRequests(decision.retryAfter());
        }
        return true;
    }
}
