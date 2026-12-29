package com.koinonia.sharing.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Who did what, without names nor texts. It is kept forever.
 *
 * @param subjectId the gift, the need, the thing, the loan, the lot or the delivery
 * @param by        {@code null} when it was the application
 */
public record SharingEvent(UUID subjectId, Kind kind, UUID by, Instant when) {

    public enum Kind {
        GIFT_OFFERED, GIFT_PUBLISHED, GIFT_RETURNED, GIFT_ARRIVED, GIFT_WITHDRAWN,
        MEDICINE_CHECKED, MEDICINE_REFUSED, PRESCRIPTION_SEEN,
        NEED_ASKED, NEED_ASSIGNED, NEED_RELEASED, NEED_HANDED, NEED_CONFIRMED, NEED_DECLINED, NEED_WITHDRAWN,
        NEEDS_READ,
        THING_OFFERED, THING_CHANGED, THING_PUBLISHED, THING_RETURNED, THING_WITHDRAWN,
        LOAN_ASKED, LOAN_ACCEPTED, LOAN_DECLINED, LOAN_CANCELLED, LOAN_CONFIRMED, LOAN_SETTLED,
        PROBLEM_REPORTED, PROBLEM_REVIEWED,
        SUPPLIES_WANTED, SUPPLIES_OFFERED, SUPPLIES_WITHDRAWN, SUPPLIES_DECLINED, SUPPLIES_RECEIVED,
        SUPPLIES_DELIVERED,
        ERASED
    }
}
