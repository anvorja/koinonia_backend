package com.koinonia.volunteers.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Something that a ministry needs people for. The ministry and the risk never change: who was accepted for one task
 * was not accepted for another.
 *
 * @param ministryId id of its scope, which says its name and who leads it
 * @param endedWhy   what those who offered themselves read when it ends before time; {@code null} when nothing
 */
public record Opportunity(UUID id, UUID ministryId, Risk risk, Details details, Status status, String endedWhy,
                          Instant createdAt, Instant changedAt, int version) {
    public static final int MAX_OPEN = 20;
    private static final int TITLE_MIN = 3;
    private static final int TITLE_MAX = 80;
    private static final int TASKS_MIN = 10;
    private static final int TASKS_MAX = 600;
    private static final int NEEDS_MAX = 300;
    private static final int SHORT_MIN = 3;
    private static final int SHORT_MAX = 120;
    private static final int WHY_MIN = 5;
    private static final int WHY_MAX = 300;
    private static final int CAPACITY_MAX = 100;

    /** @param today in the time of the church */
    public static Opportunity publish(UUID ministryId, Risk risk, Details details, LocalDate today, Instant now) {
        if (ministryId == null) {
            throw VolunteerException.invalid("Elige el ministerio.");
        }
        if (risk == null) {
            throw VolunteerException.invalid("Di si la tarea es delicada.");
        }
        return new Opportunity(UUID.randomUUID(), ministryId, risk, details.checked(today), Status.OPEN, null, now, now,
                1);
    }

    public Opportunity edit(Details given, int assigned, LocalDate today, Instant now) {
        requireOpen();
        final Details clean = given.checked(today);
        if (clean.capacity() < assigned) {
            throw VolunteerException.invalid("Cupos: ya aceptaste a " + assigned + ". Escribe ese número o uno mayor.");
        }
        return new Opportunity(id, ministryId, risk, clean, status, null, createdAt, now, version + 1);
    }

    /** The work is done. */
    public Opportunity close(Instant now) {
        return end(Status.CLOSED, null, now);
    }

    public Opportunity cancel(String why, Instant now) {
        return end(Status.CANCELLED, Texts.required(why, WHY_MIN, WHY_MAX, "Motivo"), now);
    }

    public boolean isOpen() {
        return status == Status.OPEN;
    }

    /** People may still offer themselves. */
    public boolean receives(LocalDate today) {
        return isOpen() && !today.isAfter(details.until());
    }

    private Opportunity end(Status after, String why, Instant now) {
        requireOpen();
        return new Opportunity(id, ministryId, risk, details, after, why, createdAt, now, version + 1);
    }

    private void requireOpen() {
        if (!isOpen()) {
            throw VolunteerException.changed();
        }
    }

    public enum Status {
        OPEN,
        CLOSED,
        CANCELLED
    }

    /**
     * @param needs    what the person should know or have; {@code null} when nothing
     * @param schedule in words, because each service repeats in its own way
     * @param until    last day to offer oneself
     * @param chat     WhatsApp group, only for those who were accepted; {@code null} when there is none
     */
    public record Details(String title, String tasks, String needs, String schedule, String place, int capacity,
                          LocalDate until, String chat) {
        Details checked(LocalDate today) {
            if (capacity < 1 || capacity > CAPACITY_MAX) {
                throw VolunteerException.invalid("Cupos: escribe un número entre 1 y " + CAPACITY_MAX + ".");
            }
            if (until == null || until.isBefore(today) || until.isAfter(today.plusYears(1))) {
                throw VolunteerException.invalid("Último día para ofrecerse: elige uno desde hoy y hasta en un año.");
            }
            return new Details(Texts.required(title, TITLE_MIN, TITLE_MAX, "Título").replaceAll("\\s+", " "),
                    Texts.required(tasks, TASKS_MIN, TASKS_MAX, "Qué hay que hacer"),
                    Texts.optional(needs, NEEDS_MAX, "Qué se necesita"),
                    Texts.required(schedule, SHORT_MIN, SHORT_MAX, "Cuándo"),
                    Texts.required(place, SHORT_MIN, SHORT_MAX, "Dónde"), capacity, until,
                    Texts.chat(chat));
        }
    }
}
