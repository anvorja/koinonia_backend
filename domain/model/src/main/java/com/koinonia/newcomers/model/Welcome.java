package com.koinonia.newcomers.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Someone new who wants company, until they do not need it any more: then it is deleted.
 *
 * @param accountId   {@code null} for a visitor without the application
 * @param guestName   only for that visitor
 * @param companionId who accompanies them; {@code null} while they wait
 * @param nextStep    what both agreed. The person reads it, so it never says anything about them
 * @param contactedAt the last time they talked
 */
public record Welcome(UUID id, UUID accountId, String guestName, Request request, UUID companionId, String nextStep,
                      Instant createdAt, Instant contactedAt, Instant changedAt, int version) {
    public static final int NAME_MAX = 80;
    public static final int STEP_MAX = 300;
    private static final int NAME_MIN = 2;

    public static Welcome ask(UUID accountId, Request request, Instant now) {
        return new Welcome(UUID.randomUUID(), accountId, null, request, null, null, now, null, now, 1);
    }

    /** Someone of the team writes it for a visitor who allowed it. */
    public static Welcome register(String name, Request request, Instant now) {
        final String clean = name == null ? "" : name.strip();
        if (clean.length() < NAME_MIN || clean.length() > NAME_MAX) {
            throw NewcomerException.invalid("Nombre: escribe entre 2 y 80 caracteres.");
        }
        return new Welcome(UUID.randomUUID(), null, clean, request, null, null, now, null, now, 1);
    }

    /** The person thought it better. Who accompanies them stays. */
    public Welcome correct(Request changed, Instant now) {
        return new Welcome(id, accountId, guestName, changed, companionId, nextStep, createdAt, contactedAt, now,
                version + 1);
    }

    public Welcome giveTo(UUID companion, Instant now) {
        if (companion.equals(accountId)) {
            throw NewcomerException.cannotAccompany();
        }
        return new Welcome(id, accountId, guestName, request, companion, nextStep, createdAt, contactedAt, now,
                version + 1);
    }

    /** Back to wait for someone else. What was agreed stays, because the person already read it. */
    public Welcome release(Instant now) {
        return new Welcome(id, accountId, guestName, request, null, nextStep, createdAt, contactedAt, now,
                version + 1);
    }

    /** @param step empty when nothing else was agreed */
    public Welcome contacted(String step, Instant now) {
        final String clean = step == null ? "" : step.strip();
        if (clean.length() > STEP_MAX) {
            throw NewcomerException.invalid("Próximo paso: escribe hasta " + STEP_MAX + " caracteres.");
        }
        return new Welcome(id, accountId, guestName, request, companionId, clean.isEmpty() ? null : clean, createdAt,
                now, now, version + 1);
    }

    public boolean isWaiting() {
        return companionId == null;
    }

    public boolean isWith(UUID companion) {
        return companion.equals(companionId);
    }

    @Override
    public String toString() {
        return "Welcome[" + id + "]";
    }
}
