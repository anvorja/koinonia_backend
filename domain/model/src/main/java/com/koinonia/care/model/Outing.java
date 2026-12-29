package com.koinonia.care.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** A visit to the home of someone, by people that they accepted. */
public record Outing(UUID id, UUID caseId, LocalDate day, LocalTime at, List<UUID> companions, OutingStatus status,
                     Instant createdAt, int version) {
    public static final ZoneId CHURCH = ZoneId.of("America/Bogota");
    public static final int MAX_COMPANIONS = 4;
    /** After it nobody reads the address, even if nobody said that the visit ended. */
    static final int ADDRESS_DAYS = 1;
    private static final int MAX_DAYS = 60;

    public Outing {
        companions = List.copyOf(companions);
    }

    public static Outing propose(UUID caseId, LocalDate day, LocalTime at, List<UUID> companions, boolean first,
                                 Instant now) {
        final LocalDate today = LocalDate.ofInstant(now, CHURCH);
        if (day == null || day.isBefore(today) || day.isAfter(today.plusDays(MAX_DAYS))) {
            throw CareException.invalid("Día: elige uno desde hoy y hasta en " + MAX_DAYS + " días.");
        }
        if (at == null) {
            throw CareException.invalid("Escribe la hora de la visita.");
        }
        final List<UUID> chosen = companions == null ? List.of() : companions.stream().distinct().toList();
        if (chosen.isEmpty() || chosen.size() > MAX_COMPANIONS) {
            throw CareException.invalid("Elige entre 1 y " + MAX_COMPANIONS + " personas para la visita.");
        }
        if (first && chosen.size() < 2) {
            throw CareException.twoPeople();
        }
        return new Outing(UUID.randomUUID(), caseId, day, at, chosen, OutingStatus.PROPOSED, now, 1);
    }

    public Outing answer(boolean yes, Instant now) {
        // They may also change their mind after saying yes.
        final boolean open = yes ? status == OutingStatus.PROPOSED : status.isOpen();
        if (!open || day.isBefore(LocalDate.ofInstant(now, CHURCH))) {
            throw CareException.changed();
        }
        return with(yes ? OutingStatus.ACCEPTED : OutingStatus.DECLINED);
    }

    public Outing cancel() {
        if (!status.isOpen()) {
            throw CareException.changed();
        }
        return with(OutingStatus.CANCELLED);
    }

    public Outing finish(Instant now) {
        if (status != OutingStatus.ACCEPTED) {
            throw CareException.changed();
        }
        if (day.isAfter(LocalDate.ofInstant(now, CHURCH))) {
            throw CareException.invalid("Todavía no es el día de la visita.");
        }
        return with(OutingStatus.DONE);
    }

    public boolean isFor(UUID companion) {
        return companions.contains(companion);
    }

    /** Only once the person said yes to who goes. */
    public boolean showsAddress(Instant now) {
        return status == OutingStatus.ACCEPTED
                && !LocalDate.ofInstant(now, CHURCH).isAfter(day.plusDays(ADDRESS_DAYS));
    }

    private Outing with(OutingStatus next) {
        return new Outing(id, caseId, day, at, companions, next, createdAt, version + 1);
    }
}
