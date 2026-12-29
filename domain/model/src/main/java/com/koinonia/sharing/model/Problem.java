package com.koinonia.sharing.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Something was damaged or did not come back. Both people of the loan and the pastors read it.
 *
 * @param reviewedBy {@code null} until a pastor attends it
 */
public record Problem(UUID id, UUID loanId, UUID reporterId, String text, Instant createdAt, UUID reviewedBy,
                      String outcome, Instant reviewedAt) {

    public static Problem report(Loan loan, UUID reporter, String text, Instant now) {
        if (!loan.isOut() && loan.status() != Loan.Status.BACK) {
            throw SharingException.changed();
        }
        return new Problem(UUID.randomUUID(), loan.id(), reporter, Words.required(text, Words.TEXT_MAX, "Qué pasó"),
                now, null, null, null);
    }

    public Problem review(UUID pastor, String how, Instant now) {
        if (isReviewed()) {
            throw SharingException.changed();
        }
        return new Problem(id, loanId, reporterId, text, createdAt, pastor,
                Words.required(how, Words.TEXT_MAX, "Qué acordaron"), now);
    }

    public boolean isReviewed() {
        return reviewedAt != null;
    }

    @Override
    public String toString() {
        return "Problem[" + id + "]";
    }
}
