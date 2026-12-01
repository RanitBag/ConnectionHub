package com.ranit.connectionHub.postsService.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI metadata for this service. The spec is served through the API gateway and shown in
 * the gateway's Swagger UI (http://<gateway>/swagger-ui.html), so the server URL is the
 * gateway route rather than this service's own address.
 */
@Configuration
public class OpenApiConfig {

    private static final String GATEWAY_PATH = "/api/v1/posts";
    private static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Posts Service")
                        .version("v1")
                        .description("Create posts with an image (stored in AWS S3), read posts and like/unlike them. Likes and new posts are published to Kafka for the notification service."))
                .servers(List.of(new Server().url(GATEWAY_PATH).description("Through the API gateway")))
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Paste the token returned by User Service → POST /auth/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
