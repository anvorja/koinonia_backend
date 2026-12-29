package com.koinonia.privacy.usecase;

import com.koinonia.privacy.PolicyText;
import com.koinonia.privacy.model.Policy;
import com.koinonia.privacy.model.PrivacyChoices;
import com.koinonia.privacy.model.PrivacyException;
import com.koinonia.privacy.model.gateways.PolicyRepository;
import java.util.List;
import java.util.Optional;

public class ReadPolicyUseCase implements PolicyText {
    private final PolicyRepository policies;

    public ReadPolicyUseCase(PolicyRepository policies) {
        this.policies = policies;
    }

    public Policy current() {
        return find().orElseThrow(PrivacyException::policyNotFound);
    }

    @Override
    public Optional<String> inForce() {
        return find().map(Policy::body);
    }

    private Optional<Policy> find() {
        return new PrivacyChoices(List.of(), policies.findPublished()).currentPolicy();
    }
}
