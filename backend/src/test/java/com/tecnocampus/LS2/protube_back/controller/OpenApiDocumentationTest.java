package com.tecnocampus.LS2.protube_back.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Documentation: the OpenAPI description and Swagger UI are public and describe the REST API with the JWT scheme.
 */
@SpringBootTest({
        "pro_tube.store.dir=c:",
        "pro_tube.load_initial_data=false"
})
@AutoConfigureMockMvc
class OpenApiDocumentationTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void apiDocsDescribeTheRestApiWithoutLoggingIn() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("ProTube API"))
                .andExpect(jsonPath("$.servers[0].url").value("/"))
                .andExpect(jsonPath("$.paths['/api/videos'].get").exists())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post").exists())
                .andExpect(jsonPath("$.paths['/api/favourites']").exists())
                .andExpect(jsonPath("$.paths['/api/profiles/{name}'].get").exists())
                .andExpect(jsonPath("$.paths['/api/account/profile'].put").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.tags[?(@.name == 'Videos')]").exists())
                .andExpect(jsonPath("$.tags[?(@.name == 'Profiles')]").exists());
    }

    @Test
    void everyOperationHasASummaryAndItsResponses() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                // No operation without a summary (the filter lists the ones that miss it)
                .andExpect(jsonPath("$.paths.*.*[?(!@.summary)]", empty()))
                .andExpect(jsonPath("$.paths['/api/videos/{id}'].put.summary").value("Edit a video"))
                .andExpect(jsonPath("$.paths['/api/videos/{id}'].put.responses['403'].description")
                        .value("The video belongs to someone else"))
                .andExpect(jsonPath("$.paths['/api/videos/{id}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/videos/{id}'].delete.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/api/videos'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/account'].delete.responses['204']").exists());
    }

    @Test
    void errorResponsesHaveTheErrorBody() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.ErrorResponse.properties.message").exists())
                .andExpect(jsonPath("$.paths['/api/videos/{id}'].get.responses['404'].content['application/json']"
                        + ".schema['$ref']").value("#/components/schemas/ErrorResponse"))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['401'].content['*/*']"
                        + ".schema['$ref']").value("#/components/schemas/ErrorResponse"))
                // The security filter answers 401 without a body
                .andExpect(jsonPath("$.paths['/api/auth/me'].get.responses['401'].content").doesNotExist());
    }

    @Test
    void operationsOnlyListTheirOwnResponses() throws Exception {
        // The handlers of ApiExceptionHandler (409, 413, 500...) are not added to every operation
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/auth/google/config'].get.responses.*", not(empty())))
                .andExpect(jsonPath("$.paths['/api/auth/google/config'].get.responses['400']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/videos'].get.responses['413']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/videos'].post.responses.*.description",
                        hasItem("The files are too big")));
    }

    @Test
    void apiDocsOnlyListTheRestApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/']").doesNotExist());
    }

    @Test
    void swaggerUiIsPublic() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
    }

    @Test
    void swaggerUiShortcutRedirectsToTheUi() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                // Relative, so it keeps the host and scheme of a proxy or tunnel
                .andExpect(header().string("Location", startsWith("/swagger-ui/")));
    }
}
