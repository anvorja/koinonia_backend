package com.koinonia.notices.model.gateways;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Phones where people want their notices. */
public interface DeviceRepository {
    /** A phone belongs to the last person who signed in on it. Only the newest {@code max} of each one stay. */
    void register(String token, UUID accountId, Instant now, int max);

    List<String> findTokens(UUID accountId);

    void forget(String token);

    /** Only when it is of that person. */
    void forget(String token, UUID accountId);

    void forgetAll(UUID accountId);
}
