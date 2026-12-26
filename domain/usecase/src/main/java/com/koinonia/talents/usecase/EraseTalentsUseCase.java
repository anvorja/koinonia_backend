package com.koinonia.talents.usecase;

import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.talents.model.gateways.ConnectionRepository;
import com.koinonia.talents.model.gateways.TalentRepository;
import java.util.UUID;

public class EraseTalentsUseCase implements PersonalDataHolder {
    private final TalentRepository talents;
    private final ConnectionRepository connections;

    public EraseTalentsUseCase(TalentRepository talents, ConnectionRepository connections) {
        this.talents = talents;
        this.connections = connections;
    }

    @Override
    public void erase(UUID accountId) {
        talents.deleteAll(accountId);
        connections.deleteAll(accountId);
    }
}
