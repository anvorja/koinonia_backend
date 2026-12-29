package com.koinonia.volunteers.usecase;

import com.koinonia.volunteers.StoreKeepers;
import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class FindStoreKeepersUseCase implements StoreKeepers {
    private final ClearanceRepository clearances;

    public FindStoreKeepersUseCase(ClearanceRepository clearances) {
        this.clearances = clearances;
    }

    @Override
    public List<UUID> keepers(LocalDate day) {
        return clearances.findAll().stream().filter(each -> isGood(each, day)).map(Clearance::accountId).toList();
    }

    @Override
    public boolean mayKeep(UUID accountId, LocalDate day) {
        return clearances.findByAccount(accountId).stream().anyMatch(each -> isGood(each, day));
    }

    private static boolean isGood(Clearance clearance, LocalDate day) {
        return clearance.risk() == Risk.STORE && clearance.isCurrent(day);
    }
}
