package com.koinonia.family.model;

import java.time.Instant;
import java.util.UUID;

/** A home where an adult lived. Only that adult reads it, and it does not say who else lived there. */
public record HomeStay(UUID id, UUID accountId, String home, Instant since, Instant until) {
    public static HomeStay of(HomeMember member, Home home, Instant now) {
        return new HomeStay(UUID.randomUUID(), member.accountId(), home.name(), member.since(),
                now.isBefore(member.since()) ? member.since() : now);
    }
}
