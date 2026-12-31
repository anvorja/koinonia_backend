package com.koinonia.access.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class AccountNotActiveException extends DomainException {
    public static final String CODE = "ACCOUNT_NOT_ACTIVE";
    /** They may undo it themselves. */
    public static final String OWN = "ACCOUNT_CLOSED_BY_OWNER";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy",
            Locale.of("es", "CO")).withZone(ZoneId.of("America/Bogota"));

    public AccountNotActiveException() {
        this(CODE, "Tu cuenta no está activa. Comunícate con la iglesia para recibir ayuda.");
    }

    private AccountNotActiveException(String code, String message) {
        super(code, ErrorKind.FORBIDDEN, message);
    }

    /** @param end when its data is erased */
    public static AccountNotActiveException closed(Instant end) {
        return new AccountNotActiveException(CODE, "La iglesia cerró tu cuenta. Tus datos se borran para siempre "
                + "después del " + DAY.format(end.minusSeconds(1)) + ". Si es un error, "
                + "comunícate antes con la iglesia.");
    }

    /** @param end when its data is erased */
    public static AccountNotActiveException closedByOwner(Instant end) {
        return new AccountNotActiveException(OWN, "Pediste borrar tu cuenta. Tus datos se borran para siempre después "
                + "del " + DAY.format(end.minusSeconds(1)) + ". Hasta ese día puedes recuperarla.");
    }

    /** @param end the first moment when the account works again */
    public static AccountNotActiveException until(Instant end) {
        return new AccountNotActiveException(CODE, "Tu cuenta está suspendida hasta el "
                + DAY.format(end.minusSeconds(1)) + ". Después podrás ingresar de nuevo. "
                + "Si tienes preguntas, comunícate con la iglesia.");
    }
}
