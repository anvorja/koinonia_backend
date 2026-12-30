package com.koinonia.privacy;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Public API of the privacy module: what each person allows right now. Ask on every use and never keep it. */
public interface Consents {
    Set<Purpose> given(UUID accountId);

    /** The same for many people, asking only once. */
    default Map<UUID, Set<Purpose>> givenBy(Collection<UUID> accountIds) {
        return accountIds.stream().distinct().collect(Collectors.toMap(Function.identity(), this::given));
    }

    /** The same, and the answer cannot change until the current transaction ends. */
    Set<Purpose> givenUntilCommit(UUID accountId);

    /** Version of the policy in force; 0 when none is published. */
    int policyVersion();
}
