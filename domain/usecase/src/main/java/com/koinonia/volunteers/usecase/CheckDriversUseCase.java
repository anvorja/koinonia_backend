package com.koinonia.volunteers.usecase;

import com.koinonia.volunteers.Drivers;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import java.time.LocalDate;
import java.util.UUID;

public class CheckDriversUseCase implements Drivers {
    private final ClearanceRepository clearances;

    public CheckDriversUseCase(ClearanceRepository clearances) {
        this.clearances = clearances;
    }

    @Override
    public boolean mayDrive(UUID accountId, LocalDate day) {
        return clearances.findByAccount(accountId).stream()
                .anyMatch(each -> each.risk() == Risk.DRIVING && each.isCurrent(day));
    }

    @Override
    public boolean mayDriveUntilCommit(UUID accountId, LocalDate day) {
        return clearances.findUntilCommit(accountId, Risk.DRIVING).filter(each -> each.isCurrent(day)).isPresent();
    }
}
