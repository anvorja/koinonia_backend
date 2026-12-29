package com.koinonia.volunteers.usecase;

import com.koinonia.volunteers.MedicineCheckers;
import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class FindMedicineCheckersUseCase implements MedicineCheckers {
    private final ClearanceRepository clearances;

    public FindMedicineCheckersUseCase(ClearanceRepository clearances) {
        this.clearances = clearances;
    }

    @Override
    public List<UUID> cleared(LocalDate day) {
        return clearances.findAll().stream().filter(each -> isGood(each, day)).map(Clearance::accountId).toList();
    }

    @Override
    public boolean mayCheck(UUID accountId, LocalDate day) {
        return clearances.findByAccount(accountId).stream().anyMatch(each -> isGood(each, day));
    }

    @Override
    public boolean mayCheckUntilCommit(UUID accountId, LocalDate day) {
        return clearances.findUntilCommit(accountId, Risk.MEDICINES).filter(each -> each.isCurrent(day)).isPresent();
    }

    private static boolean isGood(Clearance clearance, LocalDate day) {
        return clearance.risk() == Risk.MEDICINES && clearance.isCurrent(day);
    }
}
