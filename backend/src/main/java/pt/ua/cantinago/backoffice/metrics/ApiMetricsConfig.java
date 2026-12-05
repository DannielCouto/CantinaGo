package pt.ua.cantinago.backoffice.metrics;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Registers {@link ApiMetricsFilter} for {@code /api/*}, first in the chain so that it wraps Spring
 * Security. A registration bean rather than a {@code @Component} filter keeps it out of the
 * {@code @WebMvcTest} slices, which have no {@link ApiMetrics}.
 */
@Configuration
public class ApiMetricsConfig {

    @Bean
    FilterRegistrationBean<ApiMetricsFilter> apiMetricsFilter(ApiMetrics metrics) {
        FilterRegistrationBean<ApiMetricsFilter> registration =
                new FilterRegistrationBean<>(new ApiMetricsFilter(metrics));
        registration.addUrlPatterns("/api/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
