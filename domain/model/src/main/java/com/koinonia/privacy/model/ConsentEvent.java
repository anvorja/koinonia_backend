package com.koinonia.privacy.model;

import com.koinonia.privacy.Purpose;
import java.time.Instant;
import java.util.UUID;

/** Evidence of one decision. It is never changed: another decision is another event. */
public record ConsentEvent(UUID accountId, Purpose purpose, boolean granted, int policyVersion, Origin origin,
                           UUID actorId, Instant decidedAt) {

    public enum Origin {
        WEB,
        MOBILE
    }
}
