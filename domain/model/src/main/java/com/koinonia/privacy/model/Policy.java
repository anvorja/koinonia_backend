package com.koinonia.privacy.model;

import com.koinonia.privacy.Purpose;
import java.time.Instant;
import java.util.Set;

/**
 * A published version of the privacy policy.
 *
 * @param renews purposes that this version changed, so what was accepted before no longer counts for them
 */
public record Policy(int version, String title, String body, Instant publishedAt, Set<Purpose> renews) {
    public Policy {
        renews = Set.copyOf(renews);
    }
}
