package com.koinonia.safety;

import java.util.Optional;
import java.util.UUID;

/** What the safety module needs from whoever keeps the talents: how one reads right now. */
public interface ReportedTalents {
    /** @return its text, or empty when it is not a talent of that account */
    Optional<String> describe(UUID accountId, UUID talentId);
}
