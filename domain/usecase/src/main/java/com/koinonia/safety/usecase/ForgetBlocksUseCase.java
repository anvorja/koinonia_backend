package com.koinonia.safety.usecase;

import com.koinonia.access.AccountDataHolder;
import com.koinonia.safety.model.gateways.SafeguardRepository;
import java.util.UUID;

/** Nobody has to be kept away from an account that no longer exists. */
public class ForgetBlocksUseCase implements AccountDataHolder {
    private final SafeguardRepository safeguards;

    public ForgetBlocksUseCase(SafeguardRepository safeguards) {
        this.safeguards = safeguards;
    }

    @Override
    public void eraseAccount(UUID accountId) {
        safeguards.forget(accountId);
    }
}
