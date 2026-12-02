package com.tecnocampus.LS2.protube_back.configuration;

import com.tecnocampus.LS2.protube_back.controller.dto.ErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Documentation: OpenAPI description of the REST API, served at /v3/api-docs and browsable at /swagger-ui.html.
 * Every operation declares the JWT bearer scheme, so "Authorize" in Swagger UI sends the token of /api/auth/login;
 * public endpoints simply ignore it.
 * <p>
 * Each endpoint documents its own responses with {@code @Operation} and {@code @ApiResponse}
 * ({@code springdoc.override-with-generic-response=false}, so the handlers of ApiExceptionHandler are not added to
 * every operation). {@link #errorBodies()} gives the error responses their {@link ErrorResponse} body.
 */
@Configuration
public class OpenApiConfig {

    static final String BEARER_SCHEME = "bearerAuth";
    private static final String ERROR_SCHEMA = "#/components/schemas/ErrorResponse";

    @Bean
    public OpenAPI protubeOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("ProTube API")
                        .description("REST API of ProTube: videos, comments, ratings, favourites, subscriptions, "
                                + "analytics and accounts. Log in with POST /api/auth/login and paste the token "
                                + "in \"Authorize\" to call the endpoints that need a user.")
                        .version("v1"))
                // Relative: "Try it out" calls the host the page was opened from (also behind nginx or a tunnel)
                .addServersItem(new Server().url("/"))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }

    /**
     * Error responses (4xx/5xx) get the {@link ErrorResponse} body of ApiExceptionHandler instead of the success type
     * that springdoc copies to every declared response. 401 is the exception: the security filter answers it without
     * a body, so it has none unless the endpoint declares the ErrorResponse body itself (login, Google login, refresh).
     */
    @Bean
    public OpenApiCustomizer errorBodies() {
        return openApi -> {
            ModelConverters.getInstance().readAll(ErrorResponse.class).forEach(openApi.getComponents()::addSchemas);
            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation ->
                    operation.getResponses().forEach((code, response) -> {
                        if (!code.matches("[45]\\d\\d") || hasErrorBody(response.getContent())) {
                            return;
                        }
                        response.setContent("401".equals(code) ? null : errorBody());
                    })));
        };
    }

    private static Content errorBody() {
        return new Content().addMediaType(org.springframework.http.MediaType.APPLICATION_JSON_VALUE,
                new MediaType().schema(new Schema<>().$ref(ERROR_SCHEMA)));
    }

    private static boolean hasErrorBody(Content content) {
        return content != null && content.values().stream()
                .anyMatch(media -> media.getSchema() != null && ERROR_SCHEMA.equals(media.getSchema().get$ref()));
    }
}
