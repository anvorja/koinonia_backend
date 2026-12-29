package com.koinonia.notices.persistence;

import com.koinonia.notices.NoticeTopic;
import com.koinonia.notices.model.gateways.SilencedTopicRepository;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSilencedTopicRepository implements SilencedTopicRepository {
    private static final String ACCOUNT = "account";
    private static final String TOPIC = "topic";

    private final JdbcClient jdbc;

    JdbcSilencedTopicRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<NoticeTopic> findByAccount(UUID accountId) {
        return jdbc.sql("SELECT topic FROM notices.silenced_topic WHERE account_id = :account")
                .param(ACCOUNT, accountId).query(String.class).list().stream().map(NoticeTopic::valueOf)
                .collect(Collectors.toSet());
    }

    @Override
    public Set<UUID> whoSilenced(NoticeTopic topic, Collection<UUID> accountIds) {
        if (accountIds.isEmpty()) {
            return Set.of();
        }
        return jdbc.sql("SELECT account_id FROM notices.silenced_topic "
                        + "WHERE topic = :topic AND account_id IN (:accounts)")
                .param(TOPIC, topic.name()).param("accounts", accountIds).query(UUID.class).set();
    }

    @Override
    public void silence(UUID accountId, NoticeTopic topic) {
        jdbc.sql("INSERT INTO notices.silenced_topic (account_id, topic) VALUES (:account, :topic) "
                + "ON CONFLICT DO NOTHING").param(ACCOUNT, accountId).param(TOPIC, topic.name()).update();
    }

    @Override
    public void allow(UUID accountId, NoticeTopic topic) {
        jdbc.sql("DELETE FROM notices.silenced_topic WHERE account_id = :account AND topic = :topic")
                .param(ACCOUNT, accountId).param(TOPIC, topic.name()).update();
    }

    @Override
    public void deleteAll(UUID accountId) {
        jdbc.sql("DELETE FROM notices.silenced_topic WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }
}
