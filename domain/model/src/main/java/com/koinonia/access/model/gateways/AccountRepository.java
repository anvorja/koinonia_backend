package com.koinonia.access.model.gateways;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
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

    /** Active and verified. */
    List<UUID> findCommunity();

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

    /** What stopped each of these accounts that is suspended or closed. */
    List<StatusChange> findStops(Collection<UUID> accountIds);

    /** Accounts suspended, or closed and not erased yet, whose time is over. */
    List<UUID> findLapsed(AccountStatus status, Instant now);

    /** Forgets who a closed account was: name, identity and sessions. Its number stays for the history of others. */
    void erase(UUID accountId);

    void updateDisplayName(UUID accountId, String displayName);
}
