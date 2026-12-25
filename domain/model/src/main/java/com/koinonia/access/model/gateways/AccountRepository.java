package com.koinonia.access.model.gateways;

import com.koinonia.access.model.Account;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {
    Optional<Account> findBySubject(String subject);

    Optional<Account> findById(UUID accountId);

    /** Accounts whose name contains the text, ignoring case and accents, or whose code is exactly the text. */
    List<Account> search(String text, int limit);

    /** Accounts with at least one role that has neither ended nor expired. */
    List<Account> findWithRoles(Instant now, int limit);

    /** Stores the account unless the subject already has one, and returns the stored account in both cases. */
    Account createIfAbsent(Account account);

    void updateDisplayName(UUID accountId, String displayName);
}
