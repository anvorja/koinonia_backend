package com.koinonia.family.usecase;

import com.koinonia.family.model.gateways.TieRepository;
import com.koinonia.privacy.PersonalDataHolder;
import java.util.UUID;

public class EraseFamilyUseCase implements PersonalDataHolder {
    private final TieRepository ties;
    private final ManageHomeUseCase manageHome;
    private final ManageMinorsUseCase manageMinors;

    public EraseFamilyUseCase(TieRepository ties, ManageHomeUseCase manageHome, ManageMinorsUseCase manageMinors) {
        this.ties = ties;
        this.manageHome = manageHome;
        this.manageMinors = manageMinors;
    }

    @Override
    public void erase(UUID accountId) {
        ties.deleteAll(accountId);
        manageHome.forget(accountId);
        manageMinors.forgetAll(accountId);
    }
}
