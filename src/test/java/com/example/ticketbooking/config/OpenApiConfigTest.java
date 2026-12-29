package com.example.ticketbooking.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OpenApiConfigTest {

    @Test
    void buildsOpenApiDefinitionWithBearerJwtSecurityScheme() {
        OpenApiConfig config = new OpenApiConfig();
        OpenAPI api = config.footballTixOpenApi();

        assertNotNull(api.getInfo());
        assertEquals("FootballTix REST API", api.getInfo().getTitle());
        assertEquals("1.6.0", api.getInfo().getVersion());
        assertEquals("MIT License", api.getInfo().getLicense().getName());
        assertNotNull(api.getServers());
        assertEquals(1, api.getServers().size());
        assertEquals("/", api.getServers().get(0).getUrl());

        SecurityScheme scheme = api.getComponents().getSecuritySchemes().get(OpenApiConfig.BEARER_SCHEME_NAME);
        assertNotNull(scheme);
        assertEquals(SecurityScheme.Type.HTTP, scheme.getType());
        assertEquals("bearer", scheme.getScheme());
        assertEquals("JWT", scheme.getBearerFormat());
    }
}
