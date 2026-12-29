package com.koinonia.volunteers.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class VolunteerException extends DomainException {

    private VolunteerException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static VolunteerException invalid(String message) {
        return new VolunteerException("INVALID_SERVICE", ErrorKind.INVALID, message);
    }

    /** Same answer for what does not exist and for what this person may not see. */
    public static VolunteerException notFound() {
        return new VolunteerException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos ese servicio.");
    }

    public static VolunteerException changed() {
        return new VolunteerException("SERVICE_CHANGED", ErrorKind.CONFLICT,
                "Este servicio cambió mientras lo mirabas. Actualiza la página.");
    }

    public static VolunteerException notReady(String message) {
        return new VolunteerException("NOT_READY", ErrorKind.CONFLICT, message);
    }

    public static VolunteerException onlyCommunity() {
        return new VolunteerException("COMMUNITY_ONLY", ErrorKind.FORBIDDEN,
                "Esto se abre cuando la iglesia verifica tu cuenta.");
    }

    public static VolunteerException personNotFound() {
        return new VolunteerException("PERSON_NOT_FOUND", ErrorKind.NOT_FOUND,
                "No encontramos a esa persona, o todavía no puede servir. Revisa el código con ella.");
    }

    public static VolunteerException full() {
        return new VolunteerException("SERVICE_FULL", ErrorKind.CONFLICT, "Este servicio ya no tiene cupos.");
    }

    public static VolunteerException over() {
        return new VolunteerException("SERVICE_OVER", ErrorKind.CONFLICT, "Este servicio ya no recibe personas.");
    }

    public static VolunteerException askLater() {
        return new VolunteerException("ASK_LATER", ErrorKind.CONFLICT,
                "Por ahora no puedes ofrecerte para este servicio. Mira si hay otro.");
    }

    public static VolunteerException notCleared() {
        return new VolunteerException("NOT_CLEARED", ErrorKind.CONFLICT,
                "Esta tarea es delicada: un pastor debe autorizar primero a esa persona.");
    }

    public static VolunteerException ownClearance() {
        return new VolunteerException("OWN_CLEARANCE", ErrorKind.FORBIDDEN,
                "Nadie se autoriza a sí mismo: lo debe hacer otro pastor.");
    }

    public static VolunteerException tooMany() {
        return new VolunteerException("TOO_MANY_SERVICES", ErrorKind.CONFLICT,
                "Este ministerio ya tiene " + Opportunity.MAX_OPEN + " servicios abiertos. Cierra alguno primero.");
    }
}
