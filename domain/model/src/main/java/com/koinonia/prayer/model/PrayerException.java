package com.koinonia.prayer.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class PrayerException extends DomainException {

    private PrayerException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static PrayerException invalid(String message) {
        return new PrayerException("INVALID_PRAYER", ErrorKind.INVALID, message);
    }

    /** Same answer for what does not exist and for what this person may not see. */
    public static PrayerException notFound() {
        return new PrayerException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos esa petición.");
    }

    public static PrayerException changed() {
        return new PrayerException("PRAYER_CHANGED", ErrorKind.CONFLICT,
                "Esta petición cambió mientras la mirabas. Actualiza la página.");
    }

    public static PrayerException consentNeeded() {
        return new PrayerException("CONSENT_NEEDED", ErrorKind.CONFLICT,
                "Para escribir una petición, primero activa «Guardar mis datos» en Privacidad.");
    }

    public static PrayerException onlyCommunity() {
        return new PrayerException("COMMUNITY_ONLY", ErrorKind.FORBIDDEN,
                "Esto se abre cuando la iglesia verifica tu cuenta.");
    }

    public static PrayerException notInGroup() {
        return new PrayerException("NOT_IN_GROUP", ErrorKind.CONFLICT,
                "Ahora no puedes compartir peticiones con ese grupo. Elige otra opción.");
    }

    public static PrayerException tooMany() {
        return new PrayerException("TOO_MANY_PRAYERS", ErrorKind.CONFLICT,
                "Puedes tener hasta " + Prayer.MAX_PER_PERSON + ". Borra alguna antes de escribir otra.");
    }

    public static PrayerException ownPrayer() {
        return new PrayerException("OWN_PRAYER", ErrorKind.FORBIDDEN, "La tuya la debe revisar otra persona.");
    }
}
