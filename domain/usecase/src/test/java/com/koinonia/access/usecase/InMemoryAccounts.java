package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.StatusChange;
import com.koinonia.access.model.VerificationChange;
import com.koinonia.access.model.VerificationStatus;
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
    final List<StatusChange> statusChanges = new ArrayList<>();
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
    public boolean changeStatus(StatusChange change) {
        final Account old = findById(change.accountId()).orElseThrow();
        if (old.status() != change.previous()) {
            return false;
        }
        statusChanges.add(change);
        bySubject.put(old.subject(), new Account(old.id(), old.subject(), old.displayName(), change.current(),
                old.verification()));
        return true;
    }

    @Override
    public List<UUID> findCommunity() {
        return bySubject.values().stream().filter(each -> each.status() == AccountStatus.ACTIVE
                && each.verification() == VerificationStatus.VERIFIED).map(Account::id).toList();
    }

    @Override
    public List<StatusChange> findStops(Collection<UUID> accountIds) {
        return bySubject.values().stream().filter(each -> accountIds.contains(each.id()))
                .filter(each -> each.status() != AccountStatus.ACTIVE && !each.subject().startsWith("erased:"))
                .flatMap(each -> statusChanges.reversed().stream()
                        .filter(change -> change.accountId().equals(each.id())).limit(1)).toList();
    }

    @Override
    public List<UUID> findLapsed(AccountStatus status, Instant now) {
        return findStops(bySubject.values().stream().filter(each -> each.status() == status).map(Account::id)
                .toList()).stream().filter(stop -> stop.until() != null && !stop.until().isAfter(now))
                .map(StatusChange::accountId).toList();
    }

    @Override
    public void erase(UUID accountId) {
        final Account old = findById(accountId).orElseThrow();
        bySubject.remove(old.subject());
        bySubject.put("erased:" + accountId, new Account(accountId, "erased:" + accountId, null, old.status(),
                VerificationStatus.NOT_STARTED));
    }

    @Override
    public List<Account> search(String text, int limit) {
        return bySubject.values().stream().filter(account -> account.displayName().contains(text)).limit(limit)
                .toList();
    }

    @Override
    public Optional<Account> findByCode(String code) {
        return bySubject.values().stream().filter(account -> account.code().equalsIgnoreCase(code)).findFirst();
    }

    @Override
    public List<Account> findWithRoles(Instant now, int limit) {
        return bySubject.values().stream()
                .filter(account -> !roles.findCurrent(List.of(account.id()), now).isEmpty()).limit(limit).toList();
    }

    @Override
    public int count() {
        return bySubject.size();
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
