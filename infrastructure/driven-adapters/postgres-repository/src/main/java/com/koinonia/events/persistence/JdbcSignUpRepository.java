package com.koinonia.events.persistence;

import com.koinonia.events.model.SignUp;
import com.koinonia.events.model.gateways.SignUpRepository;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSignUpRepository implements SignUpRepository {
    private static final String EVENT = "event";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcSignUpRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<UUID, Integer> count(Collection<UUID> eventIds) {
        final Map<UUID, Integer> found = new HashMap<>();
        if (!eventIds.isEmpty()) {
            jdbc.sql("SELECT event_id, count(*) AS people FROM events.sign_up WHERE event_id IN (:events) "
                            + "GROUP BY event_id")
                    .param("events", eventIds)
                    .query(row -> {
                        found.put(row.getObject("event_id", UUID.class), row.getInt("people"));
                    });
        }
        return found;
    }

    @Override
    public List<SignUp> findByEvent(UUID eventId) {
        return jdbc.sql("SELECT * FROM events.sign_up WHERE event_id = :event").param(EVENT, eventId)
                .query((row, index) -> new SignUp(eventId, row.getObject("account_id", UUID.class),
                        row.getObject("signed_at", OffsetDateTime.class).toInstant(),
                        row.getObject("came", Boolean.class))).list();
    }

    @Override
    public List<UUID> findEvents(UUID accountId) {
        return jdbc.sql("SELECT event_id FROM events.sign_up WHERE account_id = :account").param(ACCOUNT, accountId)
                .query(UUID.class).list();
    }

    @Override
    public void add(SignUp signUp) {
        jdbc.sql("""
                        INSERT INTO events.sign_up (event_id, account_id, signed_at) VALUES (:event, :account, :when)
                        ON CONFLICT (event_id, account_id) DO NOTHING
                        """)
                .param(EVENT, signUp.eventId()).param(ACCOUNT, signUp.accountId())
                .param("when", signUp.signedAt().atOffset(ZoneOffset.UTC)).update();
    }

    @Override
    public void remove(UUID eventId, UUID accountId) {
        jdbc.sql("DELETE FROM events.sign_up WHERE event_id = :event AND account_id = :account")
                .param(EVENT, eventId).param(ACCOUNT, accountId).update();
    }

    @Override
    public boolean mark(UUID eventId, UUID accountId, Boolean came) {
        return jdbc.sql("UPDATE events.sign_up SET came = :came WHERE event_id = :event AND account_id = :account")
                .param("came", came, Types.BOOLEAN).param(EVENT, eventId).param(ACCOUNT, accountId).update() == 1;
    }

    @Override
    public void removeAll(UUID accountId) {
        jdbc.sql("DELETE FROM events.sign_up WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public int removeEndedBefore(Instant when) {
        return jdbc.sql("""
                        DELETE FROM events.sign_up USING events.church_event
                        WHERE church_event.id = sign_up.event_id AND church_event.ends_at < :when
                        """).param("when", when.atOffset(ZoneOffset.UTC)).update();
    }
}
