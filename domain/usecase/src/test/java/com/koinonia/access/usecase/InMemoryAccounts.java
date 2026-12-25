package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.gateways.AccountRepository;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemoryAccounts implements AccountRepository {
    final Map<String, Account> bySubject = new HashMap<>();

    @Override
    public Optional<Account> findBySubject(String subject) {
        return Optional.ofNullable(bySubject.get(subject));
    }

    @Override
    public Account createIfAbsent(Account account) {
        bySubject.putIfAbsent(account.subject(), account);
        return bySubject.get(account.subject());
    }

    @Override
    public void updateDisplayName(UUID accountId, String displayName) {
        bySubject.replaceAll((subject, account) -> account.id().equals(accountId)
                ? account.rename(displayName) : account);
    }
}
