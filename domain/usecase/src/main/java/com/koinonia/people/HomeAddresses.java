package com.koinonia.people;

import java.util.Optional;
import java.util.UUID;

/**
 * Public API of the people module for those who organize visits. Whoever asks must first check that the reader was
 * sent there, and leave a trace.
 */
public interface HomeAddresses {
    /** Empty when neither exists. Any of them may be {@code null}. */
    Optional<Resident> find(UUID accountId, UUID recordId);

    /**
     * @param address {@code null} when nobody wrote it
     * @param phone   {@code null} when the person does not let the church call them
     * @param adult   {@code false} only for whoever is known to be a minor
     */
    record Resident(UUID accountId, UUID recordId, String name, String address, String phone, boolean adult) {
        @Override
        public String toString() {
            return "Resident[hidden]";
        }
    }
}
