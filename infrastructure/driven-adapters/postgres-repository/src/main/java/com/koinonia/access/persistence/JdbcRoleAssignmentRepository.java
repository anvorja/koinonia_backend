package com.koinonia.access.persistence;

import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcRoleAssignmentRepository implements RoleAssignmentRepository {
    private static final String ROLE = "role";
    private static final String CHANGES_LOCK = "SELECT pg_advisory_xact_lock(hashtext('access.role_assignment'))";

    private final JdbcClient jdbc;

    JdbcRoleAssignmentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void lockChanges() {
        jdbc.sql(CHANGES_LOCK).query((row, index) -> true).single();
    }

    @Override
    public List<RoleAssignment> findCurrent(Collection<UUID> accountIds, Instant now) {
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        SELECT id, account_id, role, scope_id, granted_by, granted_at, expires_at
                        FROM access.role_assignment
                        WHERE account_id IN (:accounts) AND ended_at IS NULL
                          AND (expires_at IS NULL OR expires_at > :now)
                        ORDER BY granted_at, id
                        """)
                .param("accounts", accountIds)
                .param("now", utc(now))
                .query(JdbcRoleAssignmentRepository::toAssignment)
                .list();
    }

    @Override
    public List<RoleAssignment> findAllCurrent(Instant now) {
        return jdbc.sql("""
                        SELECT id, account_id, role, scope_id, granted_by, granted_at, expires_at
                        FROM access.role_assignment
                        WHERE ended_at IS NULL AND (expires_at IS NULL OR expires_at > :now)
                        """)
                .param("now", utc(now))
                .query(JdbcRoleAssignmentRepository::toAssignment)
                .list();
    }

    @Override
    public List<RoleAssignment> findCurrentIn(Collection<UUID> scopeIds, Instant now) {
        if (scopeIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        SELECT id, account_id, role, scope_id, granted_by, granted_at, expires_at
                        FROM access.role_assignment
                        WHERE scope_id IN (:scopes) AND ended_at IS NULL
                          AND (expires_at IS NULL OR expires_at > :now)
                        ORDER BY granted_at, id
                        """)
                .param("scopes", scopeIds)
                .param("now", utc(now))
                .query(JdbcRoleAssignmentRepository::toAssignment)
                .list();
    }

    @Override
    public void endAllIn(UUID scopeId, UUID endedBy, Instant when) {
        jdbc.sql("""
                        UPDATE access.role_assignment SET ended_at = :when, ended_by = :endedBy
                        WHERE scope_id = :scope AND ended_at IS NULL AND (expires_at IS NULL OR expires_at > :when)
                        """)
                .param("when", utc(when))
                .param("endedBy", endedBy)
                .param("scope", scopeId)
                .update();
    }

    @Override
    public void save(RoleAssignment assignment) {
        jdbc.sql("""
                        UPDATE access.role_assignment SET ended_at = expires_at
                        WHERE account_id = :account AND role = :role AND scope_id IS NOT DISTINCT FROM :scope
                          AND ended_at IS NULL AND expires_at <= :now
                        """)
                .param("account", assignment.accountId())
                .param(ROLE, assignment.role().name())
                .param("scope", assignment.scopeId(), Types.OTHER)
                .param("now", utc(assignment.grantedAt()))
                .update();
        try {
            insert(assignment);
        } catch (DuplicateKeyException duplicate) {
            throw RoleChangeException.alreadyAssigned();
        }
    }

    @Override
    public void end(UUID assignmentId, UUID endedBy, Instant when) {
        jdbc.sql("""
                        UPDATE access.role_assignment SET ended_at = :when, ended_by = :endedBy
                        WHERE id = :id AND ended_at IS NULL
                        """)
                .param("when", utc(when))
                .param("endedBy", endedBy)
                .param("id", assignmentId)
                .update();
    }

    private void insert(RoleAssignment assignment) {
        jdbc.sql("""
                        INSERT INTO access.role_assignment
                            (id, account_id, role, scope_id, granted_by, granted_at, expires_at)
                        VALUES (:id, :account, :role, :scope, :grantedBy, :grantedAt, :expiresAt)
                        """)
                .param("id", assignment.id())
                .param("account", assignment.accountId())
                .param(ROLE, assignment.role().name())
                .param("scope", assignment.scopeId(), Types.OTHER)
                .param("grantedBy", assignment.grantedBy())
                .param("grantedAt", utc(assignment.grantedAt()))
                .param("expiresAt", utc(assignment.expiresAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }

    private static RoleAssignment toAssignment(ResultSet row, int index) throws SQLException {
        return new RoleAssignment(
                row.getObject("id", UUID.class),
                row.getObject("account_id", UUID.class),
                Role.valueOf(row.getString(ROLE)),
                row.getObject("scope_id", UUID.class),
                row.getObject("granted_by", UUID.class),
                toInstant(row.getObject("granted_at", OffsetDateTime.class)),
                toInstant(row.getObject("expires_at", OffsetDateTime.class)));
    }

    private static Instant toInstant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime utc(Instant value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC);
    }
}
