package com.koinonia.access.persistence;

import com.koinonia.access.model.Invitation;
import com.koinonia.access.model.gateways.InvitationRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcInvitationRepository implements InvitationRepository {
    private final JdbcClient jdbc;

    JdbcInvitationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Invitation invitation, String codeHash) {
        jdbc.sql("""
                        INSERT INTO access.invitation (id, code_hash, invitee, created_by, created_at, expires_at)
                        VALUES (:id, :hash, :invitee, :createdBy, :createdAt, :expiresAt)
                        """)
                .param("id", invitation.id())
                .param("hash", codeHash)
                .param("invitee", invitation.invitee())
                .param("createdBy", invitation.createdBy())
                .param("createdAt", utc(invitation.createdAt()))
                .param("expiresAt", utc(invitation.expiresAt()))
                .update();
    }

    @Override
    public Optional<Invitation> lockByCodeHash(String codeHash) {
        return jdbc.sql("""
                        SELECT id, invitee, created_by, created_at, expires_at, used_by, cancelled_at
                        FROM access.invitation
                        WHERE code_hash = :hash
                        FOR UPDATE
                        """)
                .param("hash", codeHash)
                .query(JdbcInvitationRepository::toInvitation)
                .optional();
    }

    @Override
    public void markUsed(UUID invitationId, UUID accountId, Instant when) {
        jdbc.sql("UPDATE access.invitation SET used_by = :account, used_at = :when WHERE id = :id")
                .param("account", accountId)
                .param("when", utc(when))
                .param("id", invitationId)
                .update();
    }

    @Override
    public boolean cancel(UUID invitationId, UUID cancelledBy, Instant when) {
        return jdbc.sql("""
                        UPDATE access.invitation SET cancelled_by = :by, cancelled_at = :when
                        WHERE id = :id AND used_at IS NULL AND cancelled_at IS NULL AND expires_at > :when
                        """)
                .param("by", cancelledBy)
                .param("when", utc(when))
                .param("id", invitationId)
                .update() == 1;
    }

    @Override
    public List<Invitation> findLatest(int limit) {
        return jdbc.sql("""
                        SELECT id, invitee, created_by, created_at, expires_at, used_by, cancelled_at
                        FROM access.invitation
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query(JdbcInvitationRepository::toInvitation)
                .list();
    }

    private static Invitation toInvitation(ResultSet row, int index) throws SQLException {
        final OffsetDateTime cancelledAt = row.getObject("cancelled_at", OffsetDateTime.class);
        return new Invitation(
                row.getObject("id", UUID.class),
                row.getString("invitee"),
                row.getObject("created_by", UUID.class),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                row.getObject("expires_at", OffsetDateTime.class).toInstant(),
                row.getObject("used_by", UUID.class),
                cancelledAt == null ? null : cancelledAt.toInstant());
    }

    private static OffsetDateTime utc(Instant value) {
        return value.atOffset(ZoneOffset.UTC);
    }
}
