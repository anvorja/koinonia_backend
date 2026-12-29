package com.koinonia.volunteers.usecase;

import com.koinonia.volunteers.Teachers;
import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import java.time.LocalDate;
import java.util.UUID;

public class CheckTeachersUseCase implements Teachers {
    private final ClearanceRepository clearances;

    public CheckTeachersUseCase(ClearanceRepository clearances) {
        this.clearances = clearances;
    }

    @Override
    public boolean mayTeachMinors(UUID accountId, LocalDate day) {
        return clearances.findByAccount(accountId).stream().anyMatch(each -> works(each, day));
    }

    @Override
    public boolean mayTeachMinorsUntilCommit(UUID accountId, LocalDate day) {
        return clearances.findUntilCommit(accountId, Risk.MINORS).filter(each -> works(each, day)).isPresent();
    }

    private static boolean works(Clearance clearance, LocalDate day) {
        return clearance.risk() == Risk.MINORS && clearance.isCurrent(day);
    }
}
