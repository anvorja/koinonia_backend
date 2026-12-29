package com.koinonia.notices.model.gateways;

import com.koinonia.notices.NoticeTopic;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/** Only what was silenced is kept: whoever never chose receives everything. */
public interface SilencedTopicRepository {
    Set<NoticeTopic> findByAccount(UUID accountId);

    /** Those of the given people who silenced it. */
    Set<UUID> whoSilenced(NoticeTopic topic, Collection<UUID> accountIds);

    void silence(UUID accountId, NoticeTopic topic);

    void allow(UUID accountId, NoticeTopic topic);

    void deleteAll(UUID accountId);
}
