package com.koinonia.groups.persistence;

import com.koinonia.groups.model.Membership;
import com.koinonia.groups.model.gateways.MembershipRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcMembershipRepository implements MembershipRepository {
    private static final String SELECT = "SELECT * FROM groups.membership ";
    private static final String GROUP = "group";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcMembershipRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Membership> find(UUID groupId, UUID accountId) {
        return jdbc.sql(SELECT + "WHERE group_id = :group AND account_id = :account").param(GROUP, groupId)
                .param(ACCOUNT, accountId).query(JdbcMembershipRepository::read).optional();
    }

    @Override
    public List<Membership> findByGroup(UUID groupId) {
        return jdbc.sql(SELECT + "WHERE group_id = :group AND status <> 'DECLINED' ORDER BY changed_at, account_id")
                .param(GROUP, groupId).query(JdbcMembershipRepository::read).list();
    }

    @Override
    public List<Membership> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account").param(ACCOUNT, accountId)
                .query(JdbcMembershipRepository::read).list();
    }

    @Override
    public Map<UUID, Integer> count(Collection<UUID> groupIds) {
        final Map<UUID, Integer> found = new HashMap<>();
        if (!groupIds.isEmpty()) {
            jdbc.sql("SELECT group_id, count(*) AS total FROM groups.membership "
                            + "WHERE status = 'IN' AND group_id IN (:ids) GROUP BY group_id")
                    .param("ids", groupIds)
                    .query(row -> {
                        found.put(row.getObject("group_id", UUID.class), row.getInt("total"));
                    });
        }
        return found;
    }

    @Override
    public void save(Membership membership) {
        jdbc.sql("""
                        INSERT INTO groups.membership (group_id, account_id, status, message, changed_at)
                        VALUES (:group, :account, :status, :message, :changed)
                        ON CONFLICT (group_id, account_id) DO UPDATE
                        SET status = excluded.status, message = excluded.message, changed_at = excluded.changed_at
                        """)
                .param(GROUP, membership.groupId()).param(ACCOUNT, membership.accountId())
                .param("status", membership.status().name()).param("message", membership.message(), Types.VARCHAR)
                .param("changed", membership.changedAt().atOffset(ZoneOffset.UTC)).update();
    }

    @Override
    public void delete(UUID groupId, UUID accountId) {
        jdbc.sql("DELETE FROM groups.membership WHERE group_id = :group AND account_id = :account")
                .param(GROUP, groupId).param(ACCOUNT, accountId).update();
    }

    @Override
    public void deleteAll(UUID accountId) {
        jdbc.sql("DELETE FROM groups.membership WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public int deleteDeclinedBefore(Instant when) {
        return jdbc.sql("DELETE FROM groups.membership WHERE status = 'DECLINED' AND changed_at < :when")
                .param("when", when.atOffset(ZoneOffset.UTC)).update();
    }

    private static Membership read(ResultSet row, int index) throws SQLException {
        return new Membership(row.getObject("group_id", UUID.class), row.getObject("account_id", UUID.class),
                Membership.Status.valueOf(row.getString("status")), row.getString("message"),
                row.getObject("changed_at", OffsetDateTime.class).toInstant());
    }
}
