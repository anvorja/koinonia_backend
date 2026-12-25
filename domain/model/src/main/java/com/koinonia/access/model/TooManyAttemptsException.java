package com.koinonia.access.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.RetryLater;
import java.time.Duration;
import java.util.UUID;

public final class TooManyAttemptsException extends DomainException implements RetryLater {
    private static final int MINUTE = 60;

    private final LimitedAction action;
    private final UUID accountId;
    private final long seconds;

    TooManyAttemptsException(LimitedAction action, UUID accountId, Duration wait) {
        super("TOO_MANY_ATTEMPTS", ErrorKind.TOO_MANY, "Hiciste demasiados intentos. Espera "
                + inMinutes(wait) + " y vuelve a intentarlo.");
        this.action = action;
        this.accountId = accountId;
        this.seconds = Math.max(1, wait.toSeconds());
    }

    @Override
    public long retryAfterSeconds() {
        return seconds;
    }

    @Override
    public String auditText() {
        return action + " by account " + accountId;
    }

    private static String inMinutes(Duration wait) {
        final long minutes = Math.max(1, Math.ceilDiv(wait.toSeconds(), MINUTE));
        return minutes == 1 ? "1 minuto" : minutes + " minutos";
    }
}
