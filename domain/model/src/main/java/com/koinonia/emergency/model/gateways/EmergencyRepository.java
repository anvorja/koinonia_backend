package com.koinonia.emergency.model.gateways;

import com.koinonia.emergency.model.Bulletin;
import com.koinonia.emergency.model.Emergency;
import com.koinonia.emergency.model.EmergencyEvent;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmergencyRepository {
    void add(Emergency emergency);

    /** @return false, without changing anything, when someone changed it before */
    boolean update(Emergency emergency);

    Optional<Emergency> find(UUID id);

    /** Everything that changes inside an emergency goes through here first, one at a time. */
    Optional<Emergency> findForChange(UUID id);

    /** Open ones first, then the newest. */
    List<Emergency> findAll();

    void add(Bulletin bulletin);

    /** Newest first. */
    List<Bulletin> findBulletins(Collection<UUID> emergencyIds);

    List<UUID> findTeam(UUID emergencyId);

    /** @return false when that person was already there */
    boolean addToTeam(UUID emergencyId, UUID accountId);

    boolean removeFromTeam(UUID emergencyId, UUID accountId);

    void log(EmergencyEvent event);

    /** Closed before that moment and with something of the people still there. */
    List<UUID> findToErase(Instant closedBefore);
}
