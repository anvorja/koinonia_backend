package com.koinonia.nearby.usecase;

import com.koinonia.nearby.HomePlaces;
import com.koinonia.nearby.model.HomePoint;
import com.koinonia.nearby.model.gateways.HomePointRepository;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class LocateHomesUseCase implements HomePlaces {
    private final HomePointRepository homes;

    public LocateHomesUseCase(HomePointRepository homes) {
        this.homes = homes;
    }

    @Override
    public Map<UUID, Point> of(Collection<UUID> accountIds) {
        return homes.findAll(accountIds).stream().collect(Collectors.toMap(HomePoint::accountId,
                each -> new Point(each.home().latitude(), each.home().longitude())));
    }
}
