package com.koinonia.privacy.model;

import com.koinonia.privacy.Purpose;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What one person has decided, judged with the policies in force.
 *
 * @param history  every decision, oldest first
 * @param policies every published version
 */
public record PrivacyChoices(List<ConsentEvent> history, List<Policy> policies) {
    public PrivacyChoices {
        history = List.copyOf(history);
        policies = List.copyOf(policies);
    }

    public Optional<Policy> currentPolicy() {
        return policies.stream().max(Comparator.comparingInt(Policy::version));
    }

    /** What the person can decide on now. */
    public List<Purpose> offered() {
        final String text = currentPolicy().map(Policy::body).orElse("");
        return Arrays.stream(Purpose.values()).filter(purpose -> purpose.isExplainedIn(text)).toList();
    }

    public Optional<ConsentEvent> latest(Purpose purpose) {
        return history.stream().filter(event -> event.purpose() == purpose).reduce((older, newer) -> newer);
    }

    public ConsentStatus status(Purpose purpose) {
        final Optional<ConsentEvent> latest = latest(purpose);
        if (latest.isEmpty()) {
            return ConsentStatus.NOT_GIVEN;
        }
        if (!latest.get().granted()) {
            return ConsentStatus.WITHDRAWN;
        }
        final int accepted = latest.get().policyVersion();
        final boolean changed = policies.stream()
                .anyMatch(policy -> policy.version() > accepted && policy.renews().contains(purpose));
        final boolean parentMissing = purpose.parent() != null && !isGiven(purpose.parent());
        return changed || parentMissing ? ConsentStatus.RENEWAL_NEEDED : ConsentStatus.GIVEN;
    }

    public boolean isGiven(Purpose purpose) {
        return status(purpose) == ConsentStatus.GIVEN;
    }

    public Set<Purpose> given() {
        return Arrays.stream(Purpose.values()).filter(this::isGiven)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Purpose.class)));
    }

    /**
     * Accepting is only valid for the version the person was reading.
     *
     * @return purposes whose decision changes; empty when it was already like that
     */
    public List<Purpose> grant(Purpose purpose, Integer seenVersion) {
        final int current = currentPolicy().orElseThrow(PrivacyException::noPolicy).version();
        if (seenVersion == null || seenVersion != current) {
            throw PrivacyException.policyChanged();
        }
        if (!offered().contains(purpose)) {
            throw PrivacyException.notExplained();
        }
        if (purpose.parent() != null && !isGiven(purpose.parent())) {
            throw PrivacyException.needsParent();
        }
        return isGiven(purpose) ? List.of() : List.of(purpose);
    }

    /** Withdrawing one also withdraws those that depend on it, so they do not come back by themselves. */
    public List<Purpose> withdraw(Purpose purpose) {
        return Arrays.stream(Purpose.values()).filter(each -> each == purpose || each.dependsOn(purpose))
                .filter(each -> latest(each).filter(ConsentEvent::granted).isPresent()).toList();
    }
}
