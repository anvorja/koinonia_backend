package com.koinonia.access.usecase;

import com.koinonia.access.Quotas;
import com.koinonia.access.model.LimitedAction;

public class CountUsesUseCase implements Quotas {
    private final ResolveAccountUseCase resolveAccount;
    private final LimitAttemptsUseCase limitAttempts;

    public CountUsesUseCase(ResolveAccountUseCase resolveAccount, LimitAttemptsUseCase limitAttempts) {
        this.resolveAccount = resolveAccount;
        this.limitAttempts = limitAttempts;
    }

    @Override
    public void searchTalents(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.TALENT_SEARCH);
    }

    @Override
    public void askForContact(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.CONTACT_REQUEST);
    }

    @Override
    public void askFamily(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.FAMILY_REQUEST);
    }

    @Override
    public void searchNearby(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.NEARBY_SEARCH);
    }

    @Override
    public void moveHome(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.HOME_CHANGE);
    }

    @Override
    public void exportRecords(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.RECORD_EXPORT);
    }

    @Override
    public void askPrayer(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.PRAYER_REQUEST);
    }

    @Override
    public void askGroup(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.GROUP_REQUEST);
    }

    @Override
    public void signUpForEvent(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.EVENT_SIGN_UP);
    }

    @Override
    public void offerService(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.SERVICE_OFFER);
    }

    @Override
    public void askForCompany(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.COMPANY_REQUEST);
    }

    @Override
    public void askForTrip(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.TRIP_REQUEST);
    }

    @Override
    public void askAssistant(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.ASSISTANT_QUESTION);
    }

    @Override
    public void share(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.SHARING_REQUEST);
    }
}
