package com.koinonia.talents.usecase;

import com.koinonia.safety.ReportedTalents;
import com.koinonia.talents.model.gateways.TalentRepository;
import java.util.Optional;
import java.util.UUID;

public class DescribeTalentUseCase implements ReportedTalents {
    private final TalentRepository talents;

    public DescribeTalentUseCase(TalentRepository talents) {
        this.talents = talents;
    }

    @Override
    public Optional<String> describe(UUID accountId, UUID talentId) {
        return talents.findById(talentId).filter(talent -> talent.accountId().equals(accountId))
                .map(talent -> talent.description() == null ? talent.title()
                        : talent.title() + "\n" + talent.description());
    }
}
