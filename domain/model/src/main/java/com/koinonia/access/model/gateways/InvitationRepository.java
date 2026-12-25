package com.koinonia.access.model.gateways;

import com.koinonia.access.model.Invitation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository {
    void save(Invitation invitation, String codeHash);

    /** Keeps the invitation locked until the unit of work ends, so two people cannot use it at once. */
    Optional<Invitation> lockByCodeHash(String codeHash);

    void markUsed(UUID invitationId, UUID accountId, Instant when);

    /** @return false when it was not pending any more */
    boolean cancel(UUID invitationId, UUID cancelledBy, Instant when);

    /** Newest first. */
    List<Invitation> findLatest(int limit);
}
