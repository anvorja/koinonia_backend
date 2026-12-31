package com.koinonia.retention.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class RetentionException extends DomainException {
    private RetentionException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static RetentionException notAccepted() {
        return new RetentionException("NOT_ACCEPTED", ErrorKind.INVALID,
                "Marca que aceptas borrar estos datos y escribe la cantidad.");
    }

    public static RetentionException changed() {
        return new RetentionException("AMOUNT_CHANGED", ErrorKind.CONFLICT,
                "La cantidad cambió o no es la que aparece. No se borró nada: actualiza la página y revísala.");
    }
}
