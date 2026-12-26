package com.koinonia.talents.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class TalentException extends DomainException {

    private TalentException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static TalentException invalid(String message) {
        return new TalentException("INVALID_TALENT", ErrorKind.INVALID, message);
    }

    /** Same answer for what does not exist and for what this person may not see. */
    public static TalentException notFound() {
        return new TalentException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos ese talento.");
    }

    public static TalentException connectionNotFound() {
        return new TalentException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos esa solicitud.");
    }

    public static TalentException consentNeeded() {
        return new TalentException("CONSENT_NEEDED", ErrorKind.CONFLICT,
                "Para guardar tus talentos, primero activa «Guardar mis datos» en Privacidad.");
    }

    public static TalentException tooMany() {
        return new TalentException("TOO_MANY_TALENTS", ErrorKind.CONFLICT,
                "Puedes tener hasta " + Talent.MAX_PER_PERSON + ". Borra alguno antes de agregar otro.");
    }

    public static TalentException changed() {
        return new TalentException("TALENT_CHANGED", ErrorKind.CONFLICT,
                "Esto cambió mientras lo mirabas. Actualiza la página.");
    }

    public static TalentException onlyCommunity() {
        return new TalentException("COMMUNITY_ONLY", ErrorKind.FORBIDDEN,
                "Esto se abre cuando la iglesia verifica tu cuenta.");
    }

    public static TalentException profileNeeded() {
        return new TalentException("PROFILE_NEEDED", ErrorKind.CONFLICT,
                "Para escribirle a alguien, primero activa «Mostrar mi perfil» en Privacidad: así sabe quién eres.");
    }

    public static TalentException phoneNeeded() {
        return new TalentException("PHONE_NEEDED", ErrorKind.CONFLICT,
                "Para compartir tu teléfono, primero escríbelo en «Tus datos».");
    }

    public static TalentException alreadyAsked(String message) {
        return new TalentException("ALREADY_ASKED", ErrorKind.CONFLICT, message);
    }

    public static TalentException ownTalent() {
        return new TalentException("OWN_TALENT", ErrorKind.FORBIDDEN, "Los tuyos los debe revisar otra persona.");
    }
}
