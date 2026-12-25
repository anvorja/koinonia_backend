package com.koinonia.access.usecase;

import com.koinonia.access.CommunityAccess;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.gateways.AccountRepository;

public class CheckCommunityAccessUseCase implements CommunityAccess {
    private final AccountRepository accounts;

    public CheckCommunityAccessUseCase(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public boolean isGranted(String subject) {
        return subject != null && accounts.findBySubject(subject).filter(Account::canUseCommunity).isPresent();
    }
}
