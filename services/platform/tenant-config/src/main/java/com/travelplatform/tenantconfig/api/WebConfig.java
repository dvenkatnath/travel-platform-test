package com.travelplatform.tenantconfig.api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

@Configuration(proxyBeanMethods = false)
class WebConfig {

    /** ETags on the experience endpoint so the BFF re-downloads a bank's look only when it changed. */
    @Bean
    FilterRegistrationBean<ShallowEtagHeaderFilter> experienceEtags() {
        ShallowEtagHeaderFilter filter = new ShallowEtagHeaderFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                // Servlet URL patterns cannot match a wildcard mid-path, so narrow it here.
                return !request.getRequestURI().endsWith("/experience");
            }
        };
        FilterRegistrationBean<ShallowEtagHeaderFilter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("/api/v1/tenants/*");
        return registration;
    }
}
