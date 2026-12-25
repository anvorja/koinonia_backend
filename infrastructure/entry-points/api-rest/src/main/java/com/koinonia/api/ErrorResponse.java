package com.koinonia.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatusCode;

/** Only error body of the API. Clients rely on the code, never on the message. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String code, String message, int status, Instant timestamp, String correlationId,
                            Map<String, String> details) {

    public static ErrorResponse of(HttpStatusCode status, String code, String message, String correlationId,
                                   Map<String, String> details) {
        return new ErrorResponse(code, message, status.value(), Instant.now(), correlationId, details);
    }
}
