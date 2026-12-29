package com.koinonia.market.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A business or a job of someone of the community. The office reads it before the others do.
 *
 * @param answer   why it was rejected or taken back; {@code null} otherwise
 * @param lastDay  the last day it is shown; {@code null} until it is published
 * @param closedAt {@code null} while it may still be shown
 */
public record Ad(UUID id, UUID ownerId, AdDetails details, Status status, String answer, Instant createdAt,
                 LocalDate lastDay, Instant closedAt, int version) {
    public static final int MAX_PER_PERSON = 5;
    /** Days before the end when its owner is told, and may confirm it. */
    public static final int NOTICE_DAYS = 14;
    private static final int JOB_DAYS = 30;
    private static final int BUSINESS_MONTHS = 6;

    public static Ad propose(UUID owner, AdDetails details, Instant now) {
        return new Ad(UUID.randomUUID(), owner, details.validate(), Status.WAITING, null, now, null, null, 1);
    }

    /** A job that people already read does not change: they applied to what it said. */
    public Ad edit(AdDetails changed, int seen) {
        requireSeen(seen);
        if (status == Status.CLOSED || status == Status.PUBLISHED && isJob()) {
            throw MarketException.changed();
        }
        final AdDetails clean = changed.validate();
        if (clean.kind() != details.kind()) {
            throw MarketException.invalid("Un anuncio no cambia de emprendimiento a empleo. Publica otro.");
        }
        return new Ad(id, ownerId, clean, Status.WAITING, null, createdAt, null, null, version + 1);
    }

    public Ad publish(int seen, LocalDate today) {
        requireSeen(seen);
        if (status != Status.WAITING) {
            throw MarketException.changed();
        }
        return new Ad(id, ownerId, details, Status.PUBLISHED, null, createdAt, end(today), null, version + 1);
    }

    /** Its owner says that it is still true. */
    public Ad confirm(int seen, LocalDate today) {
        requireSeen(seen);
        if (!mayConfirm(today)) {
            throw MarketException.changed();
        }
        return new Ad(id, ownerId, details, status, null, createdAt, end(today), null, version + 1);
    }

    public Ad reject(String reason, int seen) {
        requireSeen(seen);
        if (status != Status.WAITING) {
            throw MarketException.changed();
        }
        return new Ad(id, ownerId, details, Status.REJECTED, Texts.reason(reason), createdAt, null, null, version + 1);
    }

    /** The office takes it back. */
    public Ad withdraw(String reason, int seen, Instant now) {
        requireSeen(seen);
        if (status != Status.PUBLISHED) {
            throw MarketException.changed();
        }
        return closed(Texts.reason(reason), now);
    }

    public Ad close(int seen, Instant now) {
        requireSeen(seen);
        if (status == Status.CLOSED) {
            throw MarketException.changed();
        }
        return closed(null, now);
    }

    public Ad expire(Instant now) {
        return closed(null, now);
    }

    public boolean isJob() {
        return details.kind() == AdDetails.Kind.JOB;
    }

    public boolean isShown(LocalDate today) {
        return status == Status.PUBLISHED && !lastDay.isBefore(today);
    }

    public boolean mayConfirm(LocalDate today) {
        return status == Status.PUBLISHED && !isJob() && !lastDay.minusDays(NOTICE_DAYS).isAfter(today);
    }

    private LocalDate end(LocalDate today) {
        return isJob() ? today.plusDays(JOB_DAYS) : today.plusMonths(BUSINESS_MONTHS);
    }

    private Ad closed(String why, Instant now) {
        return new Ad(id, ownerId, details, Status.CLOSED, why, createdAt, lastDay, now, version + 1);
    }

    private void requireSeen(int seen) {
        if (seen != version) {
            throw MarketException.changed();
        }
    }

    public enum Status {
        WAITING,
        PUBLISHED,
        REJECTED,
        CLOSED
    }
}
