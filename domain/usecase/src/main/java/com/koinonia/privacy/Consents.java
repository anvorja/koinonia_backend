package com.koinonia.privacy;

import java.util.Set;
import java.util.UUID;

/** Public API of the privacy module: what each person allows right now. Ask on every use and never keep it. */
public interface Consents {
    Set<Purpose> given(UUID accountId);

    /** The same, and the answer cannot change until the current transaction ends. */
    Set<Purpose> givenUntilCommit(UUID accountId);

    /** Version of the policy in force; 0 when none is published. */
    int policyVersion();
}
