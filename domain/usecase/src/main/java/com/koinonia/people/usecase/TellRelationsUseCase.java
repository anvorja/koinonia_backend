package com.koinonia.people.usecase;

import com.koinonia.access.ChurchRelations;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** What the office wrote, never what the person said of themselves. */
public class TellRelationsUseCase implements ChurchRelations {
    private final OfficialRecordRepository records;

    public TellRelationsUseCase(OfficialRecordRepository records) {
        this.records = records;
    }

    @Override
    public Map<UUID, String> of(Collection<UUID> accountIds) {
        return records.findMemberships(accountIds).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, each -> name(each.getValue())));
    }

    private static String name(Membership membership) {
        return membership.name();
    }
}
