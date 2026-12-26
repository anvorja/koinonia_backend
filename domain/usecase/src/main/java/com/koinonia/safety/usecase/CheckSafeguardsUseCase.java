package com.koinonia.safety.usecase;

import com.koinonia.safety.Safeguards;
import com.koinonia.safety.model.gateways.SafeguardRepository;
import java.util.UUID;

public class CheckSafeguardsUseCase implements Safeguards {
    private final SafeguardRepository safeguards;

    public CheckSafeguardsUseCase(SafeguardRepository safeguards) {
        this.safeguards = safeguards;
    }

    @Override
    public boolean areApart(UUID one, UUID other) {
        return safeguards.existsBlockBetween(one, other);
    }

    @Override
    public boolean isProfileHidden(UUID accountId) {
        return safeguards.isProfileHidden(accountId);
    }
}
