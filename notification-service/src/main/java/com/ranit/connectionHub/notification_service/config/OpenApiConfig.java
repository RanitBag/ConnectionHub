package com.ranit.connectionHub.notification_service.config;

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

    private static final String GATEWAY_PATH = "/api/v1/notifications";
    private static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Notification Service")
                        .version("v1")
                        .description("Notifications created from Kafka events (new posts, likes, connection requests). "
                                + "Failed events are retried, then parked in a dead-letter topic; redelivered events are ignored."))
                .servers(List.of(new Server().url(GATEWAY_PATH).description("Through the API gateway")))
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Paste the token returned by User Service → POST /auth/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
