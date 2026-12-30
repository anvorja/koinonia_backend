package com.koinonia.family.model.gateways;

import com.koinonia.family.model.Home;
import com.koinonia.family.model.HomeMember;
import com.koinonia.family.model.HomeStay;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface HomeRepository {
    Optional<Home> findById(UUID id);

    /** Until the transaction ends nobody else changes this home. Empty when it is gone. */
    Optional<Home> lock(UUID id);

    void open(Home home);

    void rename(Home home);

    /** With the last adult gone, the home goes too. */
    void deleteIfEmpty(UUID homeId);

    /** @return {@code false} when that person was already in it, or lives in another one */
    boolean add(HomeMember member);

    /** The adult accepted. @return {@code false} when they already live in another one */
    boolean activate(UUID memberId, Instant now);

    void remove(UUID memberId);

    /** Everything this adult brought to a home: the minors and the invitations without answer. */
    void removeBroughtBy(UUID homeId, UUID accountId);

    /** Where this adult lived before. */
    void keep(HomeStay stay);

    List<HomeStay> findStays(UUID accountId);

    void deleteStay(UUID id);

    void deleteStays(UUID accountId);

    /** @return how many were deleted */
    int deleteStaysBefore(Instant until);

    /** Those who live there and those invited, oldest first. */
    List<HomeMember> findMembers(UUID homeId);

    /** Where this adult lives, and where they are invited. */
    List<HomeMember> findByAccount(UUID accountId);

    /** Where each of these adults lives, by account. */
    Map<UUID, UUID> findHomes(Collection<UUID> accountIds);
}
