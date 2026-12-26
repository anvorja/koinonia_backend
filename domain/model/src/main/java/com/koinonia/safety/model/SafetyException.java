package com.koinonia.safety.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class SafetyException extends DomainException {

    private SafetyException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static SafetyException invalid(String message) {
        return new SafetyException("INVALID_REPORT", ErrorKind.INVALID, message);
    }

    /** Same answer for a report that does not exist and for one that this person must not know about. */
    public static SafetyException notFound() {
        return new SafetyException("REPORT_NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos esa denuncia.");
    }

    public static SafetyException personNotFound() {
        return new SafetyException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos a esa persona.");
    }

    public static SafetyException changed() {
        return new SafetyException("REPORT_CHANGED", ErrorKind.CONFLICT,
                "Otra persona cambió esta denuncia. Actualiza la página.");
    }

    public static SafetyException status(String message) {
        return new SafetyException("REPORT_STATUS", ErrorKind.CONFLICT, message);
    }

    public static SafetyException tooManyBlocks() {
        return new SafetyException("TOO_MANY_BLOCKS", ErrorKind.CONFLICT,
                "Llegaste al máximo de personas bloqueadas. Quita alguna antes de agregar otra.");
    }
}
