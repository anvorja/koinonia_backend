package com.koinonia.newcomers.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class NewcomerException extends DomainException {

    private NewcomerException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static NewcomerException invalid(String message) {
        return new NewcomerException("INVALID_WELCOME", ErrorKind.INVALID, message);
    }

    public static NewcomerException notFound() {
        return new NewcomerException("NOT_FOUND", ErrorKind.NOT_FOUND,
                "No encontramos esa solicitud. Actualiza la página.");
    }

    public static NewcomerException changed() {
        return new NewcomerException("WELCOME_CHANGED", ErrorKind.CONFLICT,
                "Esta solicitud cambió mientras la mirabas. Actualiza la página.");
    }

    public static NewcomerException consentNeeded() {
        return new NewcomerException("CONSENT_NEEDED", ErrorKind.CONFLICT,
                "Para pedir compañía, primero activa «Guardar mis datos» en Privacidad.");
    }

    public static NewcomerException onlyAdults() {
        return new NewcomerException("UNDERAGE", ErrorKind.CONFLICT,
                "Si eres menor de edad, pídelo con el adulto que te representa.");
    }

    public static NewcomerException notAllowed() {
        return new NewcomerException("PERMISSION_NEEDED", ErrorKind.INVALID,
                "Confirma que es mayor de edad y que te dio permiso para guardar sus datos y contactarle.");
    }

    public static NewcomerException alreadyWaiting() {
        return new NewcomerException("ALREADY_OPEN", ErrorKind.CONFLICT, "Ya hay una solicitud con ese teléfono.");
    }

    /** The same answer if they are not of the team or cannot be together with that person. */
    public static NewcomerException cannotAccompany() {
        return new NewcomerException("CANNOT_ACCOMPANY", ErrorKind.CONFLICT,
                "Esa persona no puede acompañar en este caso. Elige a otra.");
    }
}
