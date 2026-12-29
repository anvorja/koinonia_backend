package com.koinonia.api;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.RetryLater;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalErrorHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalErrorHandler.class);
    private static final String INVALID_REQUEST = "INVALID_REQUEST";
    private static final String INVALID_REQUEST_MESSAGE = "La solicitud no es válida.";

    @ExceptionHandler
    ResponseEntity<ErrorResponse> onDomainError(DomainException error, HttpServletRequest request) {
        final ResponseEntity<ErrorResponse> answer =
                respond(statusOf(error.getKind()), error.getCode(), error.getMessage(), request, null);
        if (error instanceof RetryLater limited) {
            log.warn("Limit exceeded: {}", limited.auditText());
            return ResponseEntity.status(answer.getStatusCode())
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(limited.retryAfterSeconds()))
                    .body(answer.getBody());
        }
        return answer;
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> onInvalidBody(MethodArgumentNotValidException error, HttpServletRequest request) {
        final Map<String, String> details = new LinkedHashMap<>();
        error.getBindingResult().getFieldErrors()
                .forEach(field -> details.putIfAbsent(field.getField(), field.getDefaultMessage()));
        return respond(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Revisa los campos marcados.", request, details);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ErrorResponse> onUnreadable(Exception error, HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, INVALID_REQUEST, INVALID_REQUEST_MESSAGE, request, null);
    }

    @ExceptionHandler({NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class,
        HttpMediaTypeNotSupportedException.class, MissingServletRequestPartException.class,
        MissingServletRequestParameterException.class, ErrorResponseException.class})
    ResponseEntity<ErrorResponse> onHttpError(Exception error, HttpServletRequest request) {
        final HttpStatusCode status = ((org.springframework.web.ErrorResponse) error).getStatusCode();
        if (status.is5xxServerError()) {
            return onUnexpected(error, request);
        }
        return respond(status, INVALID_REQUEST, INVALID_REQUEST_MESSAGE, request, null);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> onLargeFile(MaxUploadSizeExceededException error, HttpServletRequest request) {
        return respond(HttpStatus.CONTENT_TOO_LARGE, "FILE_TOO_LARGE", "El archivo es muy grande: máximo 1 MB.",
                request, null);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> onUnexpected(Exception error, HttpServletRequest request) {
        log.error("Unexpected error at {}", RequestLine.of(request), error);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Algo falló de nuestro lado. Inténtalo de nuevo en unos minutos.", request, null);
    }

    private static HttpStatus statusOf(ErrorKind kind) {
        return switch (kind) {
            case INVALID -> HttpStatus.UNPROCESSABLE_CONTENT;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case TOO_MANY -> HttpStatus.TOO_MANY_REQUESTS;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
    }

    private static ResponseEntity<ErrorResponse> respond(HttpStatusCode status, String code, String message,
                                                         HttpServletRequest request, Map<String, String> details) {
        if (!status.is5xxServerError()) {
            log.warn("Request rejected at {}: {} ({})", RequestLine.of(request), code, status.value());
        }
        return ResponseEntity.status(status)
                .body(ErrorResponse.of(status, code, message, MDC.get(CorrelationIdFilter.KEY), details));
    }
}
