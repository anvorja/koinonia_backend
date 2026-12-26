package com.koinonia.nearby.usecase;

import com.koinonia.nearby.model.gateways.HomePointRepository;
import com.koinonia.privacy.PersonalDataHolder;
import java.util.UUID;

public class EraseHomeUseCase implements PersonalDataHolder {
    private final HomePointRepository homes;

    public EraseHomeUseCase(HomePointRepository homes) {
        this.homes = homes;
    }

    @Override
    public void erase(UUID accountId) {
        homes.delete(accountId);
    }
}
