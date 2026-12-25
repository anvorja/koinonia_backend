package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.gateways.AccountRepository;
import java.util.UUID;

/** Returns the caller's own account and registers them as a visitor the first time they sign in. */
public class ResolveAccountUseCase {
    private final AccountRepository accounts;

    public ResolveAccountUseCase(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public Account resolve(String subject) {
        return accounts.findBySubject(subject)
                .orElseGet(() -> accounts.createIfAbsent(Account.visitor(UUID.randomUUID(), subject)))
                .requireActive();
    }
}
