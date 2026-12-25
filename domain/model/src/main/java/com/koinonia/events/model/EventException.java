package com.koinonia.events.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class EventException extends DomainException {

    private EventException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static EventException invalid(String message) {
        return new EventException("INVALID_EVENT", ErrorKind.INVALID, message);
    }

    public static EventException notFound() {
        return new EventException("EVENT_NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos ese encuentro.");
    }

    public static EventException changed() {
        return new EventException("EVENT_CHANGED", ErrorKind.CONFLICT,
                "Otra persona cambió este encuentro. Actualiza la página.");
    }

    public static EventException alreadyEnded() {
        return new EventException("EVENT_ENDED", ErrorKind.CONFLICT,
                "Ese encuentro ya terminó. Cambia la fecha para publicarlo.");
    }

    public static EventException notAllowedNow(String message) {
        return new EventException("EVENT_STATUS", ErrorKind.CONFLICT, message);
    }
}
