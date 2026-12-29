package com.koinonia.volunteers.persistence;

import com.koinonia.volunteers.model.Candidacy;
import com.koinonia.volunteers.model.gateways.CandidacyRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCandidacyRepository implements CandidacyRepository {
    private static final String SELECT = "SELECT * FROM volunteers.candidacy ";
    private static final String OPPORTUNITY = "opportunity";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcCandidacyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Candidacy> find(UUID opportunityId, UUID accountId) {
        return jdbc.sql(SELECT + "WHERE opportunity_id = :opportunity AND account_id = :account")
                .param(OPPORTUNITY, opportunityId).param(ACCOUNT, accountId).query(JdbcCandidacyRepository::read)
                .optional();
    }

    @Override
    public List<Candidacy> findIn(Collection<UUID> opportunityIds) {
        return opportunityIds.isEmpty() ? List.of()
                : jdbc.sql(SELECT + "WHERE opportunity_id IN (:ids) AND status <> 'DECLINED' "
                                + "ORDER BY changed_at, account_id")
                        .param("ids", opportunityIds).query(JdbcCandidacyRepository::read).list();
    }

    @Override
    public List<Candidacy> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account").param(ACCOUNT, accountId)
                .query(JdbcCandidacyRepository::read).list();
    }

    @Override
    public void save(Candidacy candidacy) {
        jdbc.sql("""
                        INSERT INTO volunteers.candidacy (opportunity_id, account_id, status, message, changed_at)
                        VALUES (:opportunity, :account, :status, :message, :changed)
                        ON CONFLICT (opportunity_id, account_id) DO UPDATE
                        SET status = excluded.status, message = excluded.message, changed_at = excluded.changed_at
                        """)
                .param(OPPORTUNITY, candidacy.opportunityId()).param(ACCOUNT, candidacy.accountId())
                .param("status", candidacy.status().name()).param("message", candidacy.message(), Types.VARCHAR)
                .param("changed", candidacy.changedAt().atOffset(ZoneOffset.UTC)).update();
    }

    @Override
    public void delete(UUID opportunityId, UUID accountId) {
        jdbc.sql("DELETE FROM volunteers.candidacy WHERE opportunity_id = :opportunity AND account_id = :account")
                .param(OPPORTUNITY, opportunityId).param(ACCOUNT, accountId).update();
    }

    @Override
    public void deleteAll(UUID accountId) {
        jdbc.sql("DELETE FROM volunteers.candidacy WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public int deleteDeclinedBefore(Instant when) {
        return jdbc.sql("DELETE FROM volunteers.candidacy WHERE status = 'DECLINED' AND changed_at < :when")
                .param("when", when.atOffset(ZoneOffset.UTC)).update();
    }

    private static Candidacy read(ResultSet row, int index) throws SQLException {
        return new Candidacy(row.getObject("opportunity_id", UUID.class), row.getObject("account_id", UUID.class),
                Candidacy.Status.valueOf(row.getString("status")), row.getString("message"),
                row.getObject("changed_at", OffsetDateTime.class).toInstant());
    }
}
