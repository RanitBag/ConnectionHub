package com.ranit.connectionHub.ConnectionsService.auth;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfigure implements WebMvcConfigurer {

    @Autowired
    private RequestInterceptor requestInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // The OpenAPI spec is fetched without a JWT (no X-User-Id header), so skip the user-id interceptor for it
        registry.addInterceptor(requestInterceptor)
                .excludePathPatterns("/v3/api-docs", "/v3/api-docs/**");
        WebMvcConfigurer.super.addInterceptors(registry);
    }
}
