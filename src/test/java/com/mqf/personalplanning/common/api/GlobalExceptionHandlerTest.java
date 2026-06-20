package com.mqf.personalplanning.common.api;

import com.jayway.jsonpath.JsonPath;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GlobalExceptionHandlerTest.TestController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
@ExtendWith(OutputCaptureExtension.class)
public class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsValidationErrorEnvelopeForInvalidRequestBody() throws Exception {
        mockMvc.perform(post("/test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("Request validation failed"))
                .andExpect(jsonPath("$.error.debugId").isNotEmpty())
                .andExpect(jsonPath("$.error.fieldErrors.name").value("must not be blank"));
    }

    @Test
    void returnsValidationErrorEnvelopeForTypeConversionFailures() throws Exception {
        mockMvc.perform(get("/uuid/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("Invalid request value"))
                .andExpect(jsonPath("$.error.debugId").isNotEmpty())
                .andExpect(jsonPath("$.error.fieldErrors").isEmpty());

        mockMvc.perform(get("/date?from=not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("Invalid request value"))
                .andExpect(jsonPath("$.error.debugId").isNotEmpty())
                .andExpect(jsonPath("$.error.fieldErrors").isEmpty());
    }

    @Test
    void returnsValidationErrorEnvelopeForMalformedJson() throws Exception {
        mockMvc.perform(post("/test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("Malformed request body"))
                .andExpect(jsonPath("$.error.debugId").isNotEmpty())
                .andExpect(jsonPath("$.error.fieldErrors").isEmpty());
    }

    @Test
    void logsInternalErrorWithResponseDebugId(CapturedOutput output) throws Exception {
        MvcResult result = mockMvc.perform(get("/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error.message").value("Internal server error"))
                .andExpect(jsonPath("$.error.debugId").isNotEmpty())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        String debugId = JsonPath.read(responseBody, "$.error.debugId");

        assertThat(responseBody).doesNotContain("sensitive boom");
        assertThat(output).contains("Unhandled exception debugId=" + debugId);
    }

    @RestController
    public static class TestController {

        @PostMapping("/test")
        public ApiResponse<String> test(@Valid @RequestBody TestRequest request) {
            return ApiResponse.ok(request.name());
        }

        @GetMapping("/uuid/{id}")
        public ApiResponse<String> uuid(@PathVariable UUID id) {
            return ApiResponse.ok(id.toString());
        }

        @GetMapping("/date")
        public ApiResponse<String> date(@RequestParam OffsetDateTime from) {
            return ApiResponse.ok(from.toString());
        }

        @GetMapping("/boom")
        public ApiResponse<String> boom() {
            throw new IllegalStateException("sensitive boom");
        }
    }

    record TestRequest(@NotBlank String name) {
    }

    @TestConfiguration
    static class TestControllerConfiguration {

        @Bean
        TestController testController() {
            return new TestController();
        }
    }
}
