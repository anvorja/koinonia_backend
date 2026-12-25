package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.VerificationChange;
import com.koinonia.access.model.gateways.AccountRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemoryAccounts implements AccountRepository {
    final Map<String, Account> bySubject = new HashMap<>();
    final List<VerificationChange> changes = new ArrayList<>();
    private final InMemoryRoles roles;

    InMemoryAccounts(InMemoryRoles roles) {
        this.roles = roles;
    }

    @Override
    public Optional<Account> findById(UUID accountId) {
        return bySubject.values().stream().filter(account -> account.id().equals(accountId)).findFirst();
    }

    @Override
    public List<Account> findAll(Collection<UUID> accountIds) {
        return bySubject.values().stream().filter(account -> accountIds.contains(account.id())).toList();
    }

    @Override
    public boolean changeVerification(VerificationChange change) {
        final Account old = findById(change.accountId()).orElseThrow();
        if (old.verification() != change.previous()) {
            return false;
        }
        changes.add(change);
        bySubject.put(old.subject(), new Account(old.id(), old.subject(), old.displayName(), old.status(),
                change.current()));
        return true;
    }

    @Override
    public List<Account> search(String text, int limit) {
        return bySubject.values().stream().filter(account -> account.displayName().contains(text)).limit(limit)
                .toList();
    }

    @Override
    public List<Account> findWithRoles(Instant now, int limit) {
        return bySubject.values().stream()
                .filter(account -> !roles.findCurrent(List.of(account.id()), now).isEmpty()).limit(limit).toList();
    }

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
