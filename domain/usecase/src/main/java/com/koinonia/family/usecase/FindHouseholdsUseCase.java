package com.koinonia.family.usecase;

import com.koinonia.family.Households;
import com.koinonia.family.model.gateways.HomeRepository;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public class FindHouseholdsUseCase implements Households {
    private final HomeRepository homes;

    public FindHouseholdsUseCase(HomeRepository homes) {
        this.homes = homes;
    }

    @Override
    public Map<UUID, UUID> of(Collection<UUID> accounts) {
        return homes.findHomes(accounts);
    }
}
