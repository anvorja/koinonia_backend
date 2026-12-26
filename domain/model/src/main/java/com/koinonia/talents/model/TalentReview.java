package com.koinonia.talents.model;

import java.time.Instant;
import java.util.UUID;

/** Evidence of who confirmed a profession and with what. It is never changed. */
public record TalentReview(UUID talentId, UUID accountId, boolean accepted, String note, UUID reviewerId,
                           Instant at) {
}
