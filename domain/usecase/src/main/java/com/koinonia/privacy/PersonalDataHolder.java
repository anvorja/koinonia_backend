package com.koinonia.privacy;

import java.util.UUID;

/** Implemented by each module that keeps data covered by {@link Purpose#PERSONAL_DATA}. */
public interface PersonalDataHolder {
    /** Runs in the transaction that withdraws the consent. */
    void erase(UUID accountId);
}
