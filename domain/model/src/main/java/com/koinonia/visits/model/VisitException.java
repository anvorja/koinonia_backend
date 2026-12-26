package com.koinonia.visits.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class VisitException extends DomainException {

    private VisitException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static VisitException invalid(String message) {
        return new VisitException("INVALID_VISIT", ErrorKind.INVALID, message);
    }

    public static VisitException notFound() {
        return new VisitException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos esa visita. Actualiza la página.");
    }

    public static VisitException changed() {
        return new VisitException("VISIT_CHANGED", ErrorKind.CONFLICT,
                "Esta visita cambió mientras la mirabas. Actualiza la página.");
    }

    public static VisitException alreadyOpen() {
        return new VisitException("ALREADY_OPEN", ErrorKind.CONFLICT, "Ya hay una visita pendiente para esta persona.");
    }

    public static VisitException addressNeeded() {
        return new VisitException("ADDRESS_NEEDED", ErrorKind.CONFLICT,
                "Primero hace falta la dirección. Escríbela y vuelve a intentarlo.");
    }

    public static VisitException consentNeeded() {
        return new VisitException("CONSENT_NEEDED", ErrorKind.CONFLICT,
                "Para pedir una visita, primero activa «Guardar mis datos» en Privacidad.");
    }

    public static VisitException underage() {
        return new VisitException("UNDERAGE", ErrorKind.CONFLICT,
                "Es menor de edad. Abre la visita desde la ficha del adulto que lo representa.");
    }

    /** The same answer if they lead nothing, do not exist or cannot be together with that person. */
    public static VisitException cannotVisit() {
        return new VisitException("CANNOT_VISIT", ErrorKind.CONFLICT,
                "Esa persona no puede hacer esta visita. Debe tener un rol de pastor, secretaría, protección o líder.");
    }
}
