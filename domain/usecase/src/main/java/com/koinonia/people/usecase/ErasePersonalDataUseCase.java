package com.koinonia.people.usecase;

import com.koinonia.people.model.gateways.PersonalDataRepository;
import com.koinonia.privacy.PersonalDataHolder;
import java.util.UUID;

public class ErasePersonalDataUseCase implements PersonalDataHolder {
    private final PersonalDataRepository personalData;

    public ErasePersonalDataUseCase(PersonalDataRepository personalData) {
        this.personalData = personalData;
    }

    @Override
    public void erase(UUID accountId) {
        personalData.delete(accountId);
    }
}
