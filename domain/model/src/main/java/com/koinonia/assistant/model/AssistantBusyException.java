package com.koinonia.assistant.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.RetryLater;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Nothing was read of the question: whoever asks has to wait. */
public final class AssistantBusyException extends DomainException implements RetryLater {
    private static final DateTimeFormatter WHEN = DateTimeFormatter
            .ofPattern("h:mm a 'del' d 'de' MMMM", Locale.forLanguageTag("es-CO"))
            .withZone(ZoneId.of("America/Bogota"));
    private static final int MINUTE = 60;

    private final String reason;
    private final long seconds;

    private AssistantBusyException(String code, String message, String reason, Duration wait) {
        super(code, ErrorKind.TOO_MANY, message);
        this.reason = reason;
        this.seconds = Math.max(1, wait.toSeconds());
    }

    public static AssistantBusyException paused(Instant until, Instant now) {
        return new AssistantBusyException("ASSISTANT_PAUSED", "El asistente está en pausa para ti hasta las "
                + WHEN.format(until) + ". Lo demás de Koinonía funciona igual.", "paused",
                Duration.between(now, until));
    }

    public static AssistantBusyException tooMany(Period period, Duration wait) {
        final long minutes = Math.max(1, Math.ceilDiv(wait.toSeconds(), MINUTE));
        final String time = minutes >= 2 * MINUTE ? Math.ceilDiv(minutes, MINUTE) + " horas"
                : minutes == 1 ? "1 minuto" : minutes + " minutos";
        return new AssistantBusyException("TOO_MANY_ATTEMPTS", "Hiciste muchas preguntas seguidas. Espera " + time
                + " y vuelve a intentarlo.", "questions in a " + period, wait);
    }

    /** One at a time for each person, and only some for the whole church. */
    public static AssistantBusyException together(Duration wait) {
        return new AssistantBusyException("ASSISTANT_BUSY", "El asistente está respondiendo otra pregunta. Espera unos "
                + "segundos y vuelve a intentarlo.", "questions at once", wait);
    }

    @Override
    public long retryAfterSeconds() {
        return seconds;
    }

    /** Without the account: only the pause is written down, and the policy says where. */
    @Override
    public String auditText() {
        return "assistant, " + reason;
    }
}
