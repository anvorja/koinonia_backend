package com.koinonia.family.persistence;

import com.koinonia.family.model.Home;
import com.koinonia.family.model.HomeMember;
import com.koinonia.family.model.gateways.HomeRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcHomeRepository implements HomeRepository {
    private static final String HOME = "SELECT id, name FROM family.home WHERE id = :id";
    private static final String MEMBERS =
            "SELECT id, home_id, account_id, minor_id, invited_by, active, since FROM family.home_member";
    private final JdbcClient jdbc;

    JdbcHomeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Home> findById(UUID id) {
        return jdbc.sql(HOME).param("id", id).query(JdbcHomeRepository::toHome).optional();
    }

    @Override
    public Optional<Home> lock(UUID id) {
        return jdbc.sql(HOME + " FOR UPDATE").param("id", id).query(JdbcHomeRepository::toHome).optional();
    }

    @Override
    public void open(Home home) {
        jdbc.sql("INSERT INTO family.home (id, name) VALUES (:id, :name)").param("id", home.id())
                .param("name", home.name()).update();
    }

    @Override
    public void deleteIfEmpty(UUID homeId) {
        jdbc.sql("""
                        DELETE FROM family.home WHERE id = :id AND NOT EXISTS (
                            SELECT FROM family.home_member WHERE home_id = :id AND active AND account_id IS NOT NULL)
                        """)
                .param("id", homeId).update();
    }

    @Override
    public boolean add(HomeMember member) {
        return jdbc.sql("""
                        INSERT INTO family.home_member (id, home_id, account_id, minor_id, invited_by, active, since)
                        VALUES (:id, :home, :account, :minor, :by, :active, :since)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", member.id())
                .param("home", member.homeId())
                .param("account", member.accountId(), Types.OTHER)
                .param("minor", member.minorId(), Types.OTHER)
                .param("by", member.invitedBy())
                .param("active", member.active())
                .param("since", member.since().atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    @Override
    public boolean activate(UUID memberId, Instant now) {
        return jdbc.sql("""
                        UPDATE family.home_member AS invited SET active = true, since = :now
                        WHERE id = :id AND NOT active AND NOT EXISTS (
                            SELECT FROM family.home_member AS other
                            WHERE other.account_id = invited.account_id AND other.active)
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC)).param("id", memberId).update() == 1;
    }

    @Override
    public void remove(UUID memberId) {
        jdbc.sql("DELETE FROM family.home_member WHERE id = :id").param("id", memberId).update();
    }

    @Override
    public void removeBroughtBy(UUID homeId, UUID accountId) {
        jdbc.sql("DELETE FROM family.home_member WHERE home_id = :home AND invited_by = :by "
                        + "AND (minor_id IS NOT NULL OR NOT active)")
                .param("home", homeId).param("by", accountId).update();
    }

    @Override
    public List<HomeMember> findMembers(UUID homeId) {
        return jdbc.sql(MEMBERS + " WHERE home_id = :home ORDER BY active DESC, since, id").param("home", homeId)
                .query(JdbcHomeRepository::toMember).list();
    }

    @Override
    public List<HomeMember> findByAccount(UUID accountId) {
        return jdbc.sql(MEMBERS + " WHERE account_id = :account ORDER BY since, id").param("account", accountId)
                .query(JdbcHomeRepository::toMember).list();
    }

    private static Home toHome(ResultSet row, int index) throws SQLException {
        return new Home(row.getObject("id", UUID.class), row.getString("name"));
    }

    private static HomeMember toMember(ResultSet row, int index) throws SQLException {
        return new HomeMember(row.getObject("id", UUID.class), row.getObject("home_id", UUID.class),
                row.getObject("account_id", UUID.class), row.getObject("minor_id", UUID.class),
                row.getObject("invited_by", UUID.class), row.getBoolean("active"),
                row.getObject("since", OffsetDateTime.class).toInstant());
    }
}
