package com.koinonia.safety.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Something that worries a person about another one. Only the team that attends it reads it.
 *
 * @param person      who it is about, in the words of the reporter
 * @param accountId   account it is about, once it is known; {@code null} until then
 * @param talent      the talent it is about, as it was read when it was reported; {@code null} if it is about none
 * @param responsible who attends it; {@code null} until someone takes it
 * @param answer      what the reporter reads when it ends
 */
public record Report(UUID id, UUID reporterId, ReportCategory category, String description, String person,
                     UUID accountId, String talent, Avoid avoid, ReportStatus status, UUID responsible,
                     ReportOutcome outcome, String answer, Instant createdAt, int version) {
    public static final int DESCRIPTION_MAX = 2000;
    public static final int PERSON_MAX = 200;
    public static final int NOTE_MAX = 1000;
    private static final int DESCRIPTION_MIN = 10;
    private static final int NOTE_MIN = 5;

    public static Report send(UUID reporterId, ReportCategory category, String description, String person,
                              UUID accountId, String talent, Avoid avoid, Instant now) {
        if (category == null) {
            throw SafetyException.invalid("Elige qué pasó.");
        }
        if (reporterId.equals(accountId)) {
            throw SafetyException.invalid("No puedes denunciar tu propia cuenta.");
        }
        final String who = person == null ? "" : person.strip();
        if (who.length() > PERSON_MAX) {
            throw SafetyException.invalid("De quién se trata: usa máximo " + PERSON_MAX + " caracteres.");
        }
        return new Report(UUID.randomUUID(), reporterId, category,
                text(description, DESCRIPTION_MIN, DESCRIPTION_MAX, "Qué pasó"), who.isEmpty() ? null : who, accountId,
                talent, avoid == null ? Avoid.NOBODY : avoid, ReportStatus.RECEIVED, null, null, null, now, 1);
    }

    /** Nobody attends what they sent or what is about them, nor what the reporter asked to keep from them. */
    public boolean isVisibleTo(Reviewer reviewer) {
        return !reviewer.id().equals(reporterId) && !reviewer.id().equals(accountId)
                && !(avoid == Avoid.PASTORS && reviewer.pastor())
                && !(avoid == Avoid.CARE_TEAM && reviewer.careTeam());
    }

    /** Also moves it from one person of the team to another. */
    public Report take(UUID reviewer) {
        requireNotClosed();
        if (reviewer.equals(responsible)) {
            throw SafetyException.status("Ya tienes a cargo esta denuncia.");
        }
        return new Report(id, reporterId, category, description, person, accountId, talent, avoid,
                ReportStatus.IN_REVIEW, reviewer, null, null, createdAt, version + 1);
    }

    /** @param account who it is about; {@code null} to undo a mistake */
    public Report about(UUID account, UUID reviewer) {
        requireAttendedBy(reviewer);
        if (reporterId.equals(account) || reviewer.equals(account)) {
            throw SafetyException.invalid("Esa cuenta es de quien denuncia o la tuya. Revisa el código.");
        }
        return new Report(id, reporterId, category, description, person, account, talent, avoid, status, responsible,
                outcome, answer, createdAt, version + 1);
    }

    public Report close(UUID reviewer, ReportOutcome result, String message) {
        requireAttendedBy(reviewer);
        if (result == null) {
            throw SafetyException.invalid("Elige cómo termina.");
        }
        return new Report(id, reporterId, category, description, person, accountId, talent, avoid, ReportStatus.CLOSED,
                responsible, result, note(message, "Respuesta"), createdAt, version + 1);
    }

    /** A decision can be reviewed, and then it belongs to whoever opens it again. */
    public Report reopen(UUID reviewer) {
        if (status != ReportStatus.CLOSED) {
            throw SafetyException.status("Esta denuncia sigue abierta.");
        }
        return new Report(id, reporterId, category, description, person, accountId, talent, avoid,
                ReportStatus.IN_REVIEW, reviewer, null, null, createdAt, version + 1);
    }

    public Report requireAttendedBy(UUID reviewer) {
        requireNotClosed();
        if (!reviewer.equals(responsible)) {
            throw SafetyException.status("Primero hazte cargo de esta denuncia.");
        }
        return this;
    }

    /** What the team writes about it. */
    public static String note(String text, String name) {
        return text(text, NOTE_MIN, NOTE_MAX, name);
    }

    private void requireNotClosed() {
        if (status == ReportStatus.CLOSED) {
            throw SafetyException.status("Esta denuncia ya terminó. Ábrela de nuevo para cambiarla.");
        }
    }

    private static String text(String text, int min, int max, String name) {
        final String clean = text == null ? "" : text.strip();
        if (clean.length() < min) {
            throw SafetyException.invalid(name + ": escribe al menos " + min + " caracteres.");
        }
        if (clean.length() > max) {
            throw SafetyException.invalid(name + ": usa máximo " + max + " caracteres.");
        }
        return clean;
    }
}
