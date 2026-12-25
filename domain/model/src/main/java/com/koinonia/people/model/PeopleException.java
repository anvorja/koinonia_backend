package com.koinonia.people.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class PeopleException extends DomainException {

    private PeopleException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    /** Same answer for someone who does not exist and for someone who chose not to be seen. */
    public static PeopleException notFound() {
        return new PeopleException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos a esa persona.");
    }

    public static PeopleException consentNeeded() {
        return new PeopleException("CONSENT_NEEDED", ErrorKind.CONFLICT,
                "Para guardar tus datos, primero autoriza que la iglesia los conserve.");
    }

    public static PeopleException underage() {
        return new PeopleException("UNDERAGE", ErrorKind.INVALID, "Si tienes menos de 18 años, tus datos los "
                + "registra la iglesia con la persona que te representa. No guardamos nada.");
    }

    public static PeopleException invalid(String message) {
        return new PeopleException("INVALID_DATA", ErrorKind.INVALID, message);
    }

    public static PeopleException ownRecord() {
        return new PeopleException("OWN_RECORD", ErrorKind.FORBIDDEN,
                "Tus datos oficiales y tus solicitudes los debe atender otra persona.");
    }

    public static PeopleException recordChanged() {
        return new PeopleException("RECORD_CHANGED", ErrorKind.CONFLICT,
                "Otra persona cambió estos datos. Actualiza la página antes de guardar.");
    }

    public static PeopleException tooManyRequests() {
        return new PeopleException("TOO_MANY_OPEN_REQUESTS", ErrorKind.CONFLICT,
                "Ya tienes varias solicitudes abiertas. Espera la respuesta antes de enviar otra.");
    }

    public static PeopleException alreadyResolved() {
        return new PeopleException("REQUEST_ALREADY_RESOLVED", ErrorKind.CONFLICT,
                "Esa solicitud ya tiene respuesta. Actualiza la página.");
    }
}
