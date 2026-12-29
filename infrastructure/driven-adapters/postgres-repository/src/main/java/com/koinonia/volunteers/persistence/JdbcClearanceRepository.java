package com.koinonia.volunteers.persistence;

import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcClearanceRepository implements ClearanceRepository {
    private static final String SELECT = "SELECT * FROM volunteers.clearance ";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcClearanceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Clearance> findUntilCommit(UUID accountId, Risk risk) {
        return jdbc.sql(SELECT + "WHERE account_id = :account AND risk = :risk FOR UPDATE").param(ACCOUNT, accountId)
                .param("risk", risk.name()).query(JdbcClearanceRepository::read).optional();
    }

    @Override
    public List<Clearance> findAll() {
        return jdbc.sql(SELECT + "ORDER BY valid_until, account_id, risk").query(JdbcClearanceRepository::read).list();
    }

    @Override
    public List<Clearance> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account ORDER BY risk").param(ACCOUNT, accountId)
                .query(JdbcClearanceRepository::read).list();
    }

    @Override
    public void save(Clearance clearance) {
        jdbc.sql("""
                        INSERT INTO volunteers.clearance (account_id, risk, basis, valid_until, given_by, given_at)
                        VALUES (:account, :risk, :basis, :until, :by, :at)
                        ON CONFLICT (account_id, risk) DO UPDATE
                        SET basis = excluded.basis, valid_until = excluded.valid_until, given_by = excluded.given_by,
                            given_at = excluded.given_at
                        """)
                .param(ACCOUNT, clearance.accountId()).param("risk", clearance.risk().name())
                .param("basis", clearance.basis()).param("until", clearance.until()).param("by", clearance.givenBy())
                .param("at", clearance.givenAt().atOffset(ZoneOffset.UTC)).update();
    }

    @Override
    public boolean delete(UUID accountId, Risk risk) {
        return jdbc.sql("DELETE FROM volunteers.clearance WHERE account_id = :account AND risk = :risk")
                .param(ACCOUNT, accountId).param("risk", risk.name()).update() == 1;
    }

    @Override
    public void deleteAll(UUID accountId) {
        jdbc.sql("DELETE FROM volunteers.clearance WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public int deleteExpiredBefore(LocalDate day) {
        return jdbc.sql("DELETE FROM volunteers.clearance WHERE valid_until < :day").param("day", day).update();
    }

    private static Clearance read(ResultSet row, int index) throws SQLException {
        return new Clearance(row.getObject("account_id", UUID.class), Risk.valueOf(row.getString("risk")),
                row.getString("basis"), row.getObject("valid_until", LocalDate.class),
                row.getObject("given_by", UUID.class), row.getObject("given_at", OffsetDateTime.class).toInstant());
    }
}
