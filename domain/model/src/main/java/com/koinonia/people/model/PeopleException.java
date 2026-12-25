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

    public static PeopleException possibleDuplicate() {
        return new PeopleException("POSSIBLE_DUPLICATE", ErrorKind.CONFLICT,
                "Ya hay una ficha con ese nombre o ese correo. Revísala antes de crear otra.");
    }

    public static PeopleException alreadyLinked() {
        return new PeopleException("RECORD_ALREADY_LINKED", ErrorKind.CONFLICT,
                "Esa ficha o esa cuenta ya están unidas a otra. La iglesia debe revisarlo.");
    }

    public static PeopleException adultsOnly() {
        return new PeopleException("ADULTS_ONLY", ErrorKind.CONFLICT,
                "Solo damos acceso a quien sabemos que es mayor de edad. Revisa su fecha de nacimiento.");
    }

    public static PeopleException emailNeeded() {
        return new PeopleException("EMAIL_NEEDED", ErrorKind.CONFLICT, "Falta su correo, con el que va a ingresar.");
    }

    public static PeopleException importNotFound() {
        return new PeopleException("IMPORT_NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos esa importación.");
    }

    public static PeopleException importFinished() {
        return new PeopleException("IMPORT_FINISHED", ErrorKind.CONFLICT,
                "Esa importación ya terminó. Actualiza la página.");
    }

    public static PeopleException importOutdated() {
        return new PeopleException("IMPORT_OUTDATED", ErrorKind.CONFLICT,
                "Las fichas cambiaron después de tu revisión. Revisa de nuevo antes de confirmar.");
    }

    public static PeopleException declarationChanged() {
        return new PeopleException("DECLARATION_CHANGED", ErrorKind.CONFLICT,
                "Esta verificación cambió o ya tiene respuesta. Actualiza la página.");
    }

    public static PeopleException alreadyInCommunity() {
        return new PeopleException("ALREADY_IN_COMMUNITY", ErrorKind.CONFLICT, "Tu cuenta ya está verificada.");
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
