package com.koinonia.volunteers.usecase;

import com.koinonia.access.MinistryLeaders;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.volunteers.model.Candidacy;
import com.koinonia.volunteers.model.Opportunity;
import com.koinonia.volunteers.model.gateways.CandidacyRepository;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import com.koinonia.volunteers.model.gateways.OpportunityRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Who served and who was cleared is kept only while it is needed. The decisions stay, without any text. */
public class EraseServiceUseCase implements PersonalDataHolder {
    static final Duration KEPT = Duration.ofDays(90);
    static final int EXPIRED_DAYS = 30;

    private final OpportunityRepository opportunities;
    private final CandidacyRepository candidacies;
    private final ClearanceRepository clearances;
    private final MinistryLeaders leaders;
    private final Clock clock;

    public EraseServiceUseCase(OpportunityRepository opportunities, CandidacyRepository candidacies,
                               ClearanceRepository clearances, MinistryLeaders leaders, Clock clock) {
        this.opportunities = opportunities;
        this.candidacies = candidacies;
        this.clearances = clearances;
        this.leaders = leaders;
        this.clock = clock;
    }

    @Override
    public void erase(UUID accountId) {
        candidacies.deleteAll(accountId);
        clearances.deleteAll(accountId);
    }

    /** Also what a ministry needed when the church closed it. */
    public int deleteOld() {
        final Instant now = clock.instant();
        final Set<UUID> open = leaders.ministries().keySet();
        return opportunities.delete(opportunities.findOpen().stream()
                        .filter(each -> !open.contains(each.ministryId())).map(Opportunity::id).toList())
                + opportunities.deleteEndedBefore(now.minus(KEPT))
                + candidacies.deleteDeclinedBefore(now.minus(Candidacy.WAIT))
                + clearances.deleteExpiredBefore(EnterServiceUseCase.today(clock).minusDays(EXPIRED_DAYS));
    }
}
