package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountNotActiveException;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.StatusChange;
import com.koinonia.access.model.gateways.AccountRepository;
import java.util.List;
import java.util.UUID;

/** Returns the caller's own account and registers them as a visitor the first time they sign in. */
public class ResolveAccountUseCase {
    private final AccountRepository accounts;

    public ResolveAccountUseCase(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public Account resolve(String subject) {
        final Account account = accounts.findBySubject(subject)
                .orElseGet(() -> accounts.createIfAbsent(Account.visitor(UUID.randomUUID(), subject)));
        if (account.status() != AccountStatus.ACTIVE) {
            // Who waits for a day is told which one. The reason stays with the church.
            accounts.findStops(List.of(account.id())).stream().filter(stop -> stop.until() != null).findFirst()
                    .ifPresent(stop -> {
                        throw stopped(stop);
                    });
        }
        return account.requireActive();
    }

    private static AccountNotActiveException stopped(StatusChange stop) {
        if (stop.current() != AccountStatus.CLOSED) {
            return AccountNotActiveException.until(stop.until());
        }
        return stop.own() ? AccountNotActiveException.closedByOwner(stop.until())
                : AccountNotActiveException.closed(stop.until());
    }
}
