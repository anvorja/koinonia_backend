package com.koinonia.welcome.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class WelcomeException extends DomainException {

    private WelcomeException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static WelcomeException invalid(String message) {
        return new WelcomeException("INVALID_TEXT", ErrorKind.INVALID, message);
    }

    public static WelcomeException notFound() {
        return new WelcomeException("TEXT_NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos ese texto.");
    }

    public static WelcomeException changed() {
        return new WelcomeException("TEXT_CHANGED", ErrorKind.CONFLICT,
                "Otra persona cambió este texto. Actualiza la página y léelo de nuevo.");
    }

    public static WelcomeException closureNotFound() {
        return new WelcomeException("CLOSURE_NOT_FOUND", ErrorKind.NOT_FOUND, "Ese aviso ya no está.");
    }

    public static WelcomeException tooManyClosures(int max) {
        return new WelcomeException("TOO_MANY_CLOSURES", ErrorKind.CONFLICT,
                "Puedes tener máximo " + max + " avisos. Quita uno que ya no haga falta.");
    }

    public static WelcomeException tooMany(int max) {
        return new WelcomeException("TOO_MANY_TEXTS", ErrorKind.CONFLICT,
                "Primeros Pasos admite máximo " + max + " textos. Cambia uno que ya exista.");
    }
}
