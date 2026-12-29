package com.koinonia.newcomers.persistence;

import com.koinonia.newcomers.model.Channel;
import com.koinonia.newcomers.model.Interest;
import com.koinonia.newcomers.model.Request;
import com.koinonia.newcomers.model.Welcome;
import com.koinonia.newcomers.model.WelcomeEvent;
import com.koinonia.newcomers.model.gateways.WelcomeRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

@Repository
class JdbcWelcomeRepository implements WelcomeRepository {
    private static final String COLUMNS = "id, account_id, guest_name, channel, phone, interests, message, "
            + "companion_id, next_step, created_at, contacted_at, changed_at, version ";
    private static final String SELECT = "SELECT " + COLUMNS + "FROM newcomers.welcome ";

    private final JdbcClient jdbc;

    JdbcWelcomeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Welcome> find(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query(JdbcWelcomeRepository::read).optional();
    }

    @Override
    public Optional<Welcome> findOf(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account").param("account", accountId)
                .query(JdbcWelcomeRepository::read).optional();
    }

    @Override
    public List<Welcome> findAll() {
        return jdbc.sql(SELECT + "ORDER BY created_at, id").query(JdbcWelcomeRepository::read).list();
    }

    @Override
    public boolean add(Welcome welcome) {
        return with(jdbc.sql("""
                INSERT INTO newcomers.welcome (id, account_id, guest_name, channel, phone, interests, message,
                                               companion_id, next_step, created_at, contacted_at, changed_at, version)
                VALUES (:id, :account, :guest, :channel, :phone, string_to_array(:interests, ','), :message,
                        :companion, :step, :created, :contacted, :changed, :version)
                ON CONFLICT DO NOTHING"""), welcome)
                .param("account", welcome.accountId(), Types.OTHER)
                .param("guest", welcome.guestName(), Types.VARCHAR)
                .param("created", at(welcome.createdAt()))
                .update() == 1;
    }

    @Override
    public boolean update(Welcome welcome) {
        return with(jdbc.sql("""
                UPDATE newcomers.welcome SET channel = :channel, phone = :phone,
                    interests = string_to_array(:interests, ','), message = :message, companion_id = :companion,
                    next_step = :step, contacted_at = :contacted, changed_at = :changed, reminded_at = NULL,
                    version = :version
                WHERE id = :id AND version = :version - 1"""), welcome).update() == 1;
    }

    @Override
    public boolean delete(UUID id, int version) {
        return jdbc.sql("DELETE FROM newcomers.welcome WHERE id = :id AND version = :version").param("id", id)
                .param("version", version).update() == 1;
    }

    @Override
    public List<Welcome> claimForgotten(Instant now, Instant quiet, Instant followed) {
        // GREATEST skips what is null.
        return jdbc.sql("UPDATE newcomers.welcome SET reminded_at = :now WHERE greatest(changed_at, reminded_at) < "
                        + "CASE WHEN companion_id IS NULL OR contacted_at IS NULL THEN CAST(:quiet AS timestamptz) "
                        + "ELSE CAST(:followed AS timestamptz) END RETURNING " + COLUMNS)
                .param("now", at(now)).param("quiet", at(quiet)).param("followed", at(followed))
                .query(JdbcWelcomeRepository::read).list();
    }

    @Override
    public int countArrivedSince(Instant when) {
        return jdbc.sql("SELECT count(DISTINCT welcome_id) FROM newcomers.welcome_event "
                        + "WHERE kind IN ('ASKED', 'REGISTERED') AND done_at >= :when")
                .param("when", at(when)).query(Integer.class).single();
    }

    @Override
    public void log(WelcomeEvent event) {
        jdbc.sql("INSERT INTO newcomers.welcome_event (welcome_id, kind, done_by, companion_id, done_at) "
                        + "VALUES (:welcome, :kind, :by, :companion, :at)")
                .param("welcome", event.welcomeId())
                .param("kind", event.kind().name())
                .param("by", event.by(), Types.OTHER)
                .param("companion", event.companionId(), Types.OTHER)
                .param("at", at(event.when()))
                .update();
    }

    private static StatementSpec with(StatementSpec sql, Welcome welcome) {
        final Request request = welcome.request();
        return sql.param("id", welcome.id())
                .param("channel", request.channel().name())
                .param("phone", request.phone(), Types.VARCHAR)
                .param("interests", request.interests().stream().map(Enum::name).sorted()
                        .collect(Collectors.joining(",")))
                .param("message", request.message(), Types.VARCHAR)
                .param("companion", welcome.companionId(), Types.OTHER)
                .param("step", welcome.nextStep(), Types.VARCHAR)
                .param("contacted", at(welcome.contactedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("changed", at(welcome.changedAt()))
                .param("version", welcome.version());
    }

    private static OffsetDateTime at(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static Welcome read(ResultSet row, int index) throws SQLException {
        final Request request = new Request(Channel.valueOf(row.getString("channel")), row.getString("phone"),
                Arrays.stream((String[]) row.getArray("interests").getArray()).map(Interest::valueOf)
                        .collect(Collectors.toSet()), row.getString("message"));
        return new Welcome(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                row.getString("guest_name"), request, row.getObject("companion_id", UUID.class),
                row.getString("next_step"), instant(row, "created_at"), instant(row, "contacted_at"),
                instant(row, "changed_at"), row.getInt("version"));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        final OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
