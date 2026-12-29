package com.koinonia.access.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class AccountNotActiveException extends DomainException {
    public static final String CODE = "ACCOUNT_NOT_ACTIVE";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy",
            Locale.of("es", "CO")).withZone(ZoneId.of("America/Bogota"));

    public AccountNotActiveException() {
        this("Tu cuenta no está activa. Comunícate con la iglesia para recibir ayuda.");
    }

    private AccountNotActiveException(String message) {
        super(CODE, ErrorKind.FORBIDDEN, message);
    }

    /** @param end when its data is erased */
    public static AccountNotActiveException closed(Instant end) {
        return new AccountNotActiveException("La iglesia cerró tu cuenta. Tus datos se borran para siempre después del "
                + DAY.format(end.minusSeconds(1)) + ". Si es un error, comunícate antes con la iglesia.");
    }

    /** @param end the first moment when the account works again */
    public static AccountNotActiveException until(Instant end) {
        return new AccountNotActiveException("Tu cuenta está suspendida hasta el " + DAY.format(end.minusSeconds(1))
                + ". Después podrás ingresar de nuevo. Si tienes preguntas, comunícate con la iglesia.");
    }
}
