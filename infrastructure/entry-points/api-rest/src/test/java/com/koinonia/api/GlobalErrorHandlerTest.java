package com.koinonia.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

class GlobalErrorHandlerTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Failing())
            .setControllerAdvice(new GlobalErrorHandler()).addFilters(new CorrelationIdFilter()).build();

    @ParameterizedTest
    @CsvSource({"INVALID,422", "NOT_FOUND,404", "CONFLICT,409", "FORBIDDEN,403", "TOO_MANY,429"})
    void eachKindOfBusinessErrorHasItsStatus(ErrorKind kind, int expected) throws Exception {
        mvc.perform(get("/domain/" + kind)).andExpect(status().is(expected))
                .andExpect(jsonPath("$.code").value("SAMPLE"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty());
    }

    @Test
    void anUnexpectedErrorNeverRevealsItsCause() throws Exception {
        mvc.perform(get("/boom")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("secreto"))));
    }

    @Test
    void frameworkErrorsKeepTheirStatusWithTheCommonBody() throws Exception {
        mvc.perform(post("/boom")).andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(get("/unavailable")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }

    @RestController
    static class Failing {
        @GetMapping("/domain/{kind}")
        void domain(@PathVariable ErrorKind kind) {
            throw new DomainException("SAMPLE", kind, "mensaje") { };
        }

        @GetMapping("/boom")
        void boom() {
            throw new IllegalStateException("secreto");
        }

        @GetMapping("/unavailable")
        void unavailable() {
            throw new ErrorResponseException(HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}
