package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.gateways.AccountRepository;

/** Changes the name the person chose to be called by. It never touches the legal name kept by the church. */
public class RenameAccountUseCase {
    private final AccountRepository accounts;
    private final ResolveAccountUseCase resolveAccount;

    public RenameAccountUseCase(AccountRepository accounts, ResolveAccountUseCase resolveAccount) {
        this.accounts = accounts;
        this.resolveAccount = resolveAccount;
    }

    public Account rename(String subject, String newName) {
        final Account renamed = resolveAccount.resolve(subject).rename(newName);
        accounts.updateDisplayName(renamed.id(), renamed.displayName());
        return renamed;
    }
}
