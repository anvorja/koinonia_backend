package com.koinonia.people.usecase;

import com.koinonia.people.model.gateways.DeclarationRepository;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import com.koinonia.privacy.PersonalDataHolder;
import java.util.UUID;

public class ErasePersonalDataUseCase implements PersonalDataHolder {
    private final PersonalDataRepository personalData;
    private final DeclarationRepository declarations;

    public ErasePersonalDataUseCase(PersonalDataRepository personalData, DeclarationRepository declarations) {
        this.personalData = personalData;
        this.declarations = declarations;
    }

    @Override
    public void erase(UUID accountId) {
        personalData.delete(accountId);
        declarations.delete(accountId);
    }
}
