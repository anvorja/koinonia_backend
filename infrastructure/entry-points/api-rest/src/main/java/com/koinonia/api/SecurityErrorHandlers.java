package com.koinonia.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** 401, 403 and 429 with the same body as every other error. The reason of a 401 is never revealed. */
@Component
public class SecurityErrorHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {
    private static final Logger log = LoggerFactory.getLogger(SecurityErrorHandlers.class);

    private final JsonMapper json;

    public SecurityErrorHandlers(JsonMapper json) {
        this.json = json;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException failure)
            throws IOException {
        write(response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Ingresa para continuar.");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException denied)
            throws IOException {
        log.warn("Request rejected at {}: ACCESS_DENIED (403)", RequestLine.of(request));
        write(response, HttpStatus.FORBIDDEN, "ACCESS_DENIED", "No tienes permiso para hacer esto.");
    }

    void tooMany(HttpServletResponse response, long seconds) throws IOException {
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(seconds));
        write(response, HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS",
                "Hay demasiadas solicitudes desde tu conexión. Inténtalo de nuevo en un minuto.");
    }

    void unreadable(HttpServletResponse response) throws IOException {
        write(response, HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "La solicitud no es válida.");
    }

    void tooLong(HttpServletResponse response) throws IOException {
        write(response, HttpStatus.CONTENT_TOO_LARGE, "TOO_LONG", "Lo que envías es demasiado largo.");
    }

    private void write(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(),
                ErrorResponse.of(status, code, message, MDC.get(CorrelationIdFilter.KEY), null));
    }
}
