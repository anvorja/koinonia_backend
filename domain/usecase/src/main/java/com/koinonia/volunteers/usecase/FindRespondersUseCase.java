package com.koinonia.volunteers.usecase;

import com.koinonia.volunteers.Responders;
import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class FindRespondersUseCase implements Responders {
    private final ClearanceRepository clearances;

    public FindRespondersUseCase(ClearanceRepository clearances) {
        this.clearances = clearances;
    }

    @Override
    public List<UUID> leaders(LocalDate day) {
        return cleared(Risk.EMERGENCY, day);
    }

    @Override
    public List<UUID> helpers(LocalDate day) {
        return cleared(Risk.RESCUE, day);
    }

    @Override
    public boolean mayHelpUntilCommit(UUID accountId, LocalDate day) {
        return clearances.findUntilCommit(accountId, Risk.RESCUE).filter(each -> each.isCurrent(day)).isPresent();
    }

    private List<UUID> cleared(Risk risk, LocalDate day) {
        return clearances.findAll().stream().filter(each -> each.risk() == risk && each.isCurrent(day))
                .map(Clearance::accountId).toList();
    }
}
