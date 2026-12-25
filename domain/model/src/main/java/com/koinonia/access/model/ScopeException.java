package com.koinonia.access.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class ScopeException extends DomainException {

    private ScopeException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    /** Same answer for one that does not exist, one that was closed and one that belongs to someone else. */
    public static ScopeException notFound() {
        return new ScopeException("NOT_FOUND", ErrorKind.NOT_FOUND,
                "No encontramos lo que buscas. Actualiza la página.");
    }

    public static ScopeException invalidName() {
        return new ScopeException("INVALID_SCOPE_NAME", ErrorKind.INVALID, "Escribe un nombre de 2 a 80 caracteres.");
    }

    public static ScopeException nameTaken() {
        return new ScopeException("SCOPE_NAME_TAKEN", ErrorKind.CONFLICT, "Ya existe uno con ese nombre.");
    }

    public static ScopeException doesNotMatchRole() {
        return new ScopeException("SCOPE_NOT_AVAILABLE", ErrorKind.INVALID,
                "Ese rol no se puede dar ahí. Actualiza la página y elige de nuevo.");
    }
}
