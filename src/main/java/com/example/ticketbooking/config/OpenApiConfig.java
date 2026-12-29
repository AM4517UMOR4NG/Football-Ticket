package com.example.ticketbooking.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI footballTixOpenApi() {
        return new OpenAPI()
                .servers(List.of(new Server()
                        .url("/")
                        .description("FootballTix API Server")))
                .info(new Info()
                        .title("FootballTix REST API")
                        .version("1.6.0")
                        .description("Football match ticketing API with JPA row-level seat locking, "
                                + "Idempotency-Key replay safety, verified Midtrans Snap webhooks, "
                                + "HMAC-SHA256 signed QR entry passes, and sanitized CSV reporting.")
                        .contact(new Contact()
                                .name("Alogo Situmorang")
                                .url("https://github.com/AM4517UMOR4NG/Football-Ticket"))
                        .license(new License()
                                .name("MIT License")
                                .url("https://opensource.org/licenses/MIT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME_NAME, new SecurityScheme()
                                .name(BEARER_SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Provide an HS512 JWT obtained from POST /api/auth/login")));
    }
}
