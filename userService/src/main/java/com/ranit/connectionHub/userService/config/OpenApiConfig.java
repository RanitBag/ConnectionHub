package com.ranit.connectionHub.userService.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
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

    private static final String GATEWAY_PATH = "/api/v1/users";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("User Service")
                        .version("v1")
                        .description("Sign up and log in (public), then view profiles and search people (JWT required). Login returns the JWT used by every protected endpoint."))
                .servers(List.of(new Server().url(GATEWAY_PATH).description("Through the API gateway")))
                // Only the /core endpoints require it (see @SecurityRequirement on UserProfileController)
                .components(new Components().addSecuritySchemes("bearerAuth", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Paste the token returned by POST /auth/login")));
    }
}
