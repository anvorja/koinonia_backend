package com.koinonia.groups.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class GroupException extends DomainException {

    private GroupException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static GroupException invalid(String message) {
        return new GroupException("INVALID_GROUP", ErrorKind.INVALID, message);
    }

    /** Same answer for what does not exist and for what this person may not see. */
    public static GroupException notFound() {
        return new GroupException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos ese grupo.");
    }

    public static GroupException changed() {
        return new GroupException("GROUP_CHANGED", ErrorKind.CONFLICT,
                "Este grupo cambió mientras lo mirabas. Actualiza la página.");
    }

    public static GroupException notReady(String message) {
        return new GroupException("NOT_READY", ErrorKind.CONFLICT, message);
    }

    public static GroupException onlyCommunity() {
        return new GroupException("COMMUNITY_ONLY", ErrorKind.FORBIDDEN,
                "Esto se abre cuando la iglesia verifica tu cuenta.");
    }

    /** The same for whoever does not exist, may not host or is blocked. */
    public static GroupException personNotFound() {
        return new GroupException("PERSON_NOT_FOUND", ErrorKind.NOT_FOUND,
                "No encontramos a esa persona. Revisa el código con ella.");
    }

    public static GroupException alreadyInOne() {
        return new GroupException("ALREADY_IN_GROUP", ErrorKind.CONFLICT,
                "Ya estás en un grupo. Puedes entrar a otro en «Grupos en hogares».");
    }

    public static GroupException full() {
        return new GroupException("GROUP_FULL", ErrorKind.CONFLICT, "Este grupo ya no tiene cupos.");
    }

    public static GroupException noHost() {
        return new GroupException("NO_HOST", ErrorKind.CONFLICT,
                "Todavía falta que alguien confirme que recibe el grupo en su casa.");
    }

    public static GroupException ownGroup() {
        return new GroupException("OWN_GROUP", ErrorKind.FORBIDDEN, "Tu propuesta la debe revisar otra persona.");
    }

    public static GroupException ownPause() {
        return new GroupException("OWN_GROUP", ErrorKind.FORBIDDEN,
                "Tú lideras este grupo: lo debe reactivar otra persona autorizada.");
    }

    public static GroupException ownLeadership() {
        return new GroupException("OWN_GROUP", ErrorKind.FORBIDDEN,
                "No puedes ponerte como líder. Pídeselo a otra persona autorizada.");
    }

    public static GroupException paused() {
        return new GroupException("GROUP_PAUSED", ErrorKind.CONFLICT, "Este grupo está suspendido por ahora.");
    }

    public static GroupException noMeeting() {
        return new GroupException("NO_MEETING", ErrorKind.CONFLICT,
                "Ese día ya no hay reunión. Actualiza la página.");
    }

    public static GroupException tooMany() {
        return new GroupException("TOO_MANY_GROUPS", ErrorKind.CONFLICT,
                "Puedes tener hasta " + Group.MAX_PROPOSALS + " propuestas a la vez. Retira alguna primero.");
    }

    public static GroupException offerNotFound() {
        return new GroupException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos esa casa. Actualiza la página.");
    }

    public static GroupException offerChanged() {
        return new GroupException("OFFER_CHANGED", ErrorKind.CONFLICT,
                "Esta oferta cambió mientras la mirabas. Actualiza la página.");
    }

    public static GroupException leaderBusy() {
        return new GroupException("TOO_MANY_GROUPS", ErrorKind.CONFLICT,
                "Esa persona ya tiene " + Group.MAX_PROPOSALS + " propuestas sin aprobar. Elige a otra.");
    }

    public static GroupException ownHome() {
        return new GroupException("OWN_HOME", ErrorKind.FORBIDDEN, "Es tu casa: la debe revisar otro pastor.");
    }

    public static GroupException onlyPastors() {
        return new GroupException("PASTORS_ONLY", ErrorKind.FORBIDDEN, "Cada casa la aprueba un pastor.");
    }

    public static GroupException askLater() {
        return new GroupException("ASK_LATER", ErrorKind.CONFLICT,
                "Por ahora no puedes pedir ingreso a este grupo. Mira si hay otro cerca.");
    }
}
