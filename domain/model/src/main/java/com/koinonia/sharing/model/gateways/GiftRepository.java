package com.koinonia.sharing.model.gateways;

import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.Need;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What people give, and what they need. Lock a gift before the need that receives it. */
public interface GiftRepository {
    /** Nobody else changes it until the current transaction ends. */
    Optional<Gift> findForChange(UUID id);

    Optional<Gift> find(UUID id);

    List<Gift> findByGiver(UUID accountId);

    /** Neither handed over nor returned. The one that waits longest goes first. */
    List<Gift> findOpen();

    void add(Gift gift);

    /** @return {@code false} when someone changed it before */
    boolean update(Gift gift);

    void delete(UUID id);

    Optional<Need> findNeed(UUID id);

    Optional<Need> findNeedForChange(UUID id);

    /** Who receives this gift. */
    Optional<Need> findReceiverForChange(UUID giftId);

    List<Need> findNeedsOf(UUID accountId);

    /** Those that wait, those with a gift and those without confirmation. The one that waits longest goes first. */
    List<Need> findOpenNeeds();

    void addNeed(Need need);

    boolean updateNeed(Need need);

    void deleteNeed(UUID id);

    /**
     * @param ended     what ended before is deleted
     * @param forgotten and so is what nobody attended since then
     */
    int deleteBefore(Instant ended, Instant forgotten);
}
