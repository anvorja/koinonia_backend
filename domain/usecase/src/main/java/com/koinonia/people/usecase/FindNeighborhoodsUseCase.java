package com.koinonia.people.usecase;

import com.koinonia.people.Neighborhoods;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public class FindNeighborhoodsUseCase implements Neighborhoods {
    private final PersonalDataRepository personalData;

    public FindNeighborhoodsUseCase(PersonalDataRepository personalData) {
        this.personalData = personalData;
    }

    @Override
    public Map<UUID, String> of(Collection<UUID> accountIds) {
        return personalData.findNeighborhoods(accountIds);
    }
}
