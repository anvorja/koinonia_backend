package com.koinonia.privacy.usecase;

import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.privacy.model.Policy;
import com.koinonia.privacy.model.PrivacyChoices;
import com.koinonia.privacy.model.gateways.ConsentRepository;
import com.koinonia.privacy.model.gateways.PolicyRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class CheckConsentsUseCase implements Consents {
    private final ConsentRepository consents;
    private final PolicyRepository policies;

    public CheckConsentsUseCase(ConsentRepository consents, PolicyRepository policies) {
        this.consents = consents;
        this.policies = policies;
    }

    @Override
    public Set<Purpose> given(UUID accountId) {
        return choices(accountId).given();
    }

    @Override
    public Set<Purpose> givenUntilCommit(UUID accountId) {
        consents.lock(accountId);
        return given(accountId);
    }

    @Override
    public int policyVersion() {
        return new PrivacyChoices(List.of(), policies.findPublished()).currentPolicy().map(Policy::version).orElse(0);
    }

    PrivacyChoices choices(UUID accountId) {
        return new PrivacyChoices(consents.findAll(accountId), policies.findPublished());
    }
}
