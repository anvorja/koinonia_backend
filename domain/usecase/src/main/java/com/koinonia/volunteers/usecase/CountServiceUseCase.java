package com.koinonia.volunteers.usecase;

import com.koinonia.access.MinistryLeaders;
import com.koinonia.volunteers.ServiceFigures;
import com.koinonia.volunteers.model.Candidacy;
import com.koinonia.volunteers.model.Opportunity;
import com.koinonia.volunteers.model.gateways.CandidacyRepository;
import com.koinonia.volunteers.model.gateways.OpportunityRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public class CountServiceUseCase implements ServiceFigures {
    private final MinistryLeaders leaders;
    private final OpportunityRepository opportunities;
    private final CandidacyRepository candidacies;
    private final Clock clock;

    public CountServiceUseCase(MinistryLeaders leaders, OpportunityRepository opportunities,
                               CandidacyRepository candidacies, Clock clock) {
        this.leaders = leaders;
        this.opportunities = opportunities;
        this.candidacies = candidacies;
        this.clock = clock;
    }

    @Override
    public Count open() {
        final LocalDate today = EnterServiceUseCase.today(clock);
        final Set<UUID> ministries = leaders.ministries().keySet();
        final List<Opportunity> found = opportunities.findOpen().stream()
                .filter(each -> each.receives(today) && ministries.contains(each.ministryId())).toList();
        // Those that were declined do not come.
        final List<Candidacy> offers = candidacies.findIn(found.stream().map(Opportunity::id).toList());
        final Map<UUID, List<Candidacy>> byService = offers.stream()
                .collect(Collectors.groupingBy(Candidacy::opportunityId));
        return new Count(found.size(),
                found.stream().mapToInt(each -> Math.max(0, each.details().capacity() - (int) byService
                        .getOrDefault(each.id(), List.of()).stream().filter(Candidacy::isAssigned).count())).sum(),
                (int) found.stream().filter(each -> !byService.containsKey(each.id())).count(),
                (int) offers.stream().filter(each -> !each.isAssigned()).count());
    }
}
