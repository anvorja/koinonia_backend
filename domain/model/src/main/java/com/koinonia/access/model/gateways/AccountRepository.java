package com.koinonia.access.model.gateways;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.StatusChange;
import com.koinonia.access.model.VerificationChange;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {
    Optional<Account> findBySubject(String subject);

    Optional<Account> findById(UUID accountId);

    List<Account> findAll(Collection<UUID> accountIds);

    /** Accounts whose name contains the text, ignoring case and accents, or whose code is exactly the text. */
    List<Account> search(String text, int limit);

    /** Empty too when two accounts share the code, because nobody could tell which one it is. */
    Optional<Account> findByCode(String code);

    /** Accounts with at least one role that has neither ended nor expired. */
    List<Account> findWithRoles(Instant now, int limit);

    int count();

    /** Stores the account unless the subject already has one, and returns the stored account in both cases. */
    Account createIfAbsent(Account account);

    /**
     * Changes the verification and records it.
     *
     * @return false, without changing anything, when the previous status is no longer the expected one
     */
    boolean changeVerification(VerificationChange change);

    /**
     * Changes the status and records it.
     *
     * @return false, without changing anything, when the previous status is no longer the expected one
     */
    boolean changeStatus(StatusChange change);

    /** Suspension in force of each of these accounts that has one. */
    List<StatusChange> findSuspensions(Collection<UUID> accountIds);

    /** Suspended accounts whose time is over. */
    List<UUID> findLapsedSuspensions(Instant now);

    void updateDisplayName(UUID accountId, String displayName);
}
