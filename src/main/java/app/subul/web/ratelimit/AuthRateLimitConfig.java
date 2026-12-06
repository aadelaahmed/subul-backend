package app.subul.web.ratelimit;

import java.time.Clock;

import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers {@link AuthRateLimitFilter} on the sign-in paths, just before Spring Security. */
@Configuration(proxyBeanMethods = false)
class AuthRateLimitConfig {

    @Bean
    FilterRegistrationBean<AuthRateLimitFilter> authRateLimitFilter(AuthRateLimitProperties props, Clock clock) {
        TokenBuckets buckets = new TokenBuckets(props.burst(), props.perMinute(), clock);
        FilterRegistrationBean<AuthRateLimitFilter> registration =
                new FilterRegistrationBean<>(new AuthRateLimitFilter(buckets));
        registration.addUrlPatterns("/api/v1/auth/*");
        // Before security: a refused request costs no token parsing or database work.
        registration.setOrder(SecurityFilterProperties.DEFAULT_FILTER_ORDER - 1);
        registration.setEnabled(props.enabled());
        return registration;
    }
}
