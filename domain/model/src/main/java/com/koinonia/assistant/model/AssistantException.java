package com.koinonia.assistant.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class AssistantException extends DomainException {
    private AssistantException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static AssistantException invalid(String message) {
        return new AssistantException("INVALID_QUESTION", ErrorKind.INVALID, message);
    }

    public static AssistantException notFound() {
        return new AssistantException("NOT_FOUND", ErrorKind.NOT_FOUND, "No la encontramos. Actualiza la página.");
    }

    public static AssistantException changed() {
        return new AssistantException("ASSISTANT_CHANGED", ErrorKind.CONFLICT,
                "Esto cambió mientras lo mirabas. Actualiza la página.");
    }

    public static AssistantException notReady(String message) {
        return new AssistantException("NOT_READY", ErrorKind.CONFLICT, message);
    }

    public static AssistantException unavailable(String message) {
        return new AssistantException("ASSISTANT_UNAVAILABLE", ErrorKind.UNAVAILABLE, message);
    }
}
