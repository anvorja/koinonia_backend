package com.koinonia.privacy.usecase;

import com.koinonia.privacy.model.Policy;
import com.koinonia.privacy.model.PrivacyChoices;
import com.koinonia.privacy.model.PrivacyException;
import com.koinonia.privacy.model.gateways.PolicyRepository;
import java.util.List;

public class ReadPolicyUseCase {
    private final PolicyRepository policies;

    public ReadPolicyUseCase(PolicyRepository policies) {
        this.policies = policies;
    }

    public Policy current() {
        return new PrivacyChoices(List.of(), policies.findPublished()).currentPolicy()
                .orElseThrow(PrivacyException::policyNotFound);
    }
}
