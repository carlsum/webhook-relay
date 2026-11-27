package io.github.carlsum.webhookrelay.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class WebConfig implements WebMvcConfigurer {

    private final ApiKeyInterceptor apiKeys;
    private final RateLimitInterceptor rateLimits;

    WebConfig(ApiKeyInterceptor apiKeys, RateLimitInterceptor rateLimits) {
        this.apiKeys = apiKeys;
        this.rateLimits = rateLimits;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Order matters: authenticate first, then rate limit the authenticated client.
        registry.addInterceptor(apiKeys).addPathPatterns("/api/**");
        registry.addInterceptor(rateLimits).addPathPatterns("/api/**");
    }

    /**
     * The dashboard is a single-page app. Its routes only exist in the browser, so a reload or
     * shared link on one of them must still load index.html.
     */
    @Controller
    static class DashboardRoutes {

        @GetMapping({"/endpoints", "/deliveries", "/deliveries/{id}", "/send"})
        String dashboard() {
            return "forward:/index.html";
        }
    }
}
