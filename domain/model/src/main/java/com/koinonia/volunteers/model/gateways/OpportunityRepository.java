package com.koinonia.volunteers.model.gateways;

import com.koinonia.volunteers.model.Opportunity;
import com.koinonia.volunteers.model.VolunteerEvent;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OpportunityRepository {
    /** Nobody else changes it or who serves in it until the current transaction ends. */
    Optional<Opportunity> findForChange(UUID id);

    List<Opportunity> findAll(Collection<UUID> ids);

    List<Opportunity> findOpen();

    /** Newest first, also those that ended. */
    List<Opportunity> findByMinistries(Collection<UUID> ministryIds);

    void add(Opportunity opportunity);

    /** @return false, without changing anything, when someone else changed it first */
    boolean update(Opportunity opportunity);

    /** With everyone who offered to serve in it. */
    int delete(Collection<UUID> ids);

    int deleteEndedBefore(Instant when);

    void log(VolunteerEvent event);
}
