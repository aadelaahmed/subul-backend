package app.subul.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Adds a "bearer" scheme so the Swagger UI "Authorize" button accepts our JWT. */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    static final String BEARER = "bearer";

    @Bean
    OpenAPI subulOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Subul API").version("v1")
                        .description("Islamic lessons organized by abwab (topics by need)."))
                .components(new Components().addSecuritySchemes(BEARER,
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                // Public endpoints ignore the token, so attaching it everywhere is harmless.
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
