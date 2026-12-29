package com.koinonia.volunteers.usecase;

import com.koinonia.volunteers.HomeCompanions;
import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class CheckHomeCompanionsUseCase implements HomeCompanions {
    private final ClearanceRepository clearances;

    public CheckHomeCompanionsUseCase(ClearanceRepository clearances) {
        this.clearances = clearances;
    }

    @Override
    public List<UUID> cleared(LocalDate day) {
        return clearances.findAll().stream().filter(each -> isGood(each, day)).map(Clearance::accountId).toList();
    }

    @Override
    public boolean isCleared(UUID accountId, LocalDate day) {
        return clearances.findByAccount(accountId).stream().anyMatch(each -> isGood(each, day));
    }

    @Override
    public boolean isClearedUntilCommit(UUID accountId, LocalDate day) {
        return clearances.findUntilCommit(accountId, Risk.VULNERABLE).filter(each -> each.isCurrent(day)).isPresent();
    }

    private static boolean isGood(Clearance clearance, LocalDate day) {
        return clearance.risk() == Risk.VULNERABLE && clearance.isCurrent(day);
    }
}
