package com.koinonia.privacy.persistence;

import com.koinonia.privacy.Purpose;
import com.koinonia.privacy.model.ConsentEvent;
import com.koinonia.privacy.model.gateways.ConsentRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcConsentRepository implements ConsentRepository {
    private final JdbcClient jdbc;

    JdbcConsentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void lock(UUID accountId) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended('consent:' || :account, 0))")
                .param("account", accountId.toString()).query((row, index) -> true).single();
    }

    @Override
    public List<ConsentEvent> findAll(UUID accountId) {
        return jdbc.sql("""
                        SELECT account_id, purpose, granted, policy_version, origin, actor_id, decided_at
                        FROM privacy.consent_event WHERE account_id = :account ORDER BY id
                        """)
                .param("account", accountId)
                .query((row, index) -> new ConsentEvent(row.getObject("account_id", UUID.class),
                        Purpose.valueOf(row.getString("purpose")), row.getBoolean("granted"),
                        row.getInt("policy_version"), ConsentEvent.Origin.valueOf(row.getString("origin")),
                        row.getObject("actor_id", UUID.class),
                        row.getObject("decided_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Override
    public void add(ConsentEvent event) {
        jdbc.sql("""
                        INSERT INTO privacy.consent_event (account_id, purpose, audience, granted, policy_version,
                                                           origin, actor_id, decided_at)
                        VALUES (:account, :purpose, :audience, :granted, :version, :origin, :actor, :at)
                        """)
                .param("account", event.accountId())
                .param("purpose", event.purpose().name())
                .param("audience", event.purpose().audience().name())
                .param("granted", event.granted())
                .param("version", event.policyVersion())
                .param("origin", event.origin().name())
                .param("actor", event.actorId())
                .param("at", event.decidedAt().atOffset(ZoneOffset.UTC))
                .update();
    }
}
