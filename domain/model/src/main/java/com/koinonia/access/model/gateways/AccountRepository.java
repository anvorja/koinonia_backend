package com.koinonia.access.model.gateways;

import com.koinonia.access.model.Account;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {
    Optional<Account> findBySubject(String subject);

    /** Stores the account unless the subject already has one, and returns the stored account in both cases. */
    Account createIfAbsent(Account account);

    void updateDisplayName(UUID accountId, String displayName);
}
