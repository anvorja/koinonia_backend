package com.koinonia.sharing.persistence;

import com.koinonia.sharing.model.Loan;
import com.koinonia.sharing.model.Problem;
import com.koinonia.sharing.model.SharingEvent;
import com.koinonia.sharing.model.Thing;
import com.koinonia.sharing.model.gateways.LoanRepository;
import com.koinonia.sharing.model.gateways.SharingLog;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

@Repository
class JdbcLoanRepository implements LoanRepository, SharingLog {
    private static final String THING = "SELECT id, owner_id, title, details, conditions, status, reason, created_at, "
            + "changed_at, version FROM sharing.thing ";
    private static final String LOAN = "SELECT id, thing_id, borrower_id, first_day, last_day, message, status, "
            + "owner_said, borrower_said, borrower_phone, owner_phone, forget, created_at, changed_at, version "
            + "FROM sharing.loan ";
    private static final String PROBLEM = "SELECT id, loan_id, reporter_id, body, created_at, reviewed_by, outcome, "
            + "reviewed_at FROM sharing.problem ";
    private static final String BY_ID = "WHERE id = :id";
    private static final String ID = "id";
    private static final String IDS = "ids";
    private static final String STATUS = "status";
    private static final String CREATED = "created_at";
    private static final String VERSION = "version";

    private final JdbcClient jdbc;

    JdbcLoanRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Thing> findForChange(UUID id) {
        return jdbc.sql(THING + BY_ID + " FOR UPDATE").param(ID, id).query(JdbcLoanRepository::readThing).optional();
    }

    @Override
    public List<Thing> findAll(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : jdbc.sql(THING + "WHERE id IN (:ids)").param(IDS, ids)
                .query(JdbcLoanRepository::readThing).list();
    }

    @Override
    public List<Thing> findByOwner(UUID accountId) {
        return jdbc.sql(THING + "WHERE owner_id = :id ORDER BY created_at DESC, id").param(ID, accountId)
                .query(JdbcLoanRepository::readThing).list();
    }

    @Override
    public List<Thing> findOpen() {
        return jdbc.sql(THING + "WHERE status IN ('WAITING', 'AVAILABLE') ORDER BY created_at, id")
                .query(JdbcLoanRepository::readThing).list();
    }

    @Override
    public void add(Thing thing) {
        with(jdbc.sql("""
                INSERT INTO sharing.thing (id, owner_id, title, details, conditions, status, reason, created_at,
                                           changed_at, version)
                VALUES (:id, :owner, :title, :details, :conditions, :status, :reason, :created, :changed,
                        :version)"""), thing)
                .param("owner", thing.ownerId()).param("created", at(thing.createdAt())).update();
    }

    @Override
    public boolean update(Thing thing) {
        return with(jdbc.sql("""
                UPDATE sharing.thing SET title = :title, details = :details, conditions = :conditions,
                    status = :status, reason = :reason, changed_at = :changed, version = :version
                WHERE id = :id AND version = :version - 1"""), thing).update() == 1;
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM sharing.thing " + BY_ID).param(ID, id).update();
    }

    @Override
    public Optional<Loan> findLoan(UUID id) {
        return jdbc.sql(LOAN + BY_ID).param(ID, id).query(JdbcLoanRepository::readLoan).optional();
    }

    @Override
    public List<Loan> findLoans(Collection<UUID> thingIds) {
        return thingIds.isEmpty() ? List.of()
                : jdbc.sql(LOAN + "WHERE thing_id IN (:ids) ORDER BY created_at DESC, id").param(IDS, thingIds)
                .query(JdbcLoanRepository::readLoan).list();
    }

    @Override
    public List<Loan> findByBorrower(UUID accountId) {
        return jdbc.sql(LOAN + "WHERE borrower_id = :id ORDER BY created_at DESC, id").param(ID, accountId)
                .query(JdbcLoanRepository::readLoan).list();
    }

    @Override
    public List<Loan> findOpenLoans() {
        return jdbc.sql(LOAN + "WHERE status IN ('ASKED', 'ACCEPTED', 'LENT') ORDER BY last_day, id")
                .query(JdbcLoanRepository::readLoan).list();
    }

    @Override
    public void addLoan(Loan loan) {
        with(jdbc.sql("""
                INSERT INTO sharing.loan (id, thing_id, borrower_id, first_day, last_day, message, status, owner_said,
                                          borrower_said, borrower_phone, owner_phone, forget, created_at, changed_at,
                                          version)
                VALUES (:id, :thing, :borrower, :first, :last, :message, :status, :ownerSaid, :borrowerSaid,
                        :borrowerPhone, :ownerPhone, :forget, :created, :changed, :version)"""), loan)
                .param("thing", loan.thingId()).param("borrower", loan.borrowerId()).param("first", loan.firstDay())
                .param("last", loan.lastDay()).param("created", at(loan.createdAt())).update();
    }

    @Override
    public boolean updateLoan(Loan loan) {
        return with(jdbc.sql("""
                UPDATE sharing.loan SET message = :message, status = :status, owner_said = :ownerSaid,
                    borrower_said = :borrowerSaid, borrower_phone = :borrowerPhone, owner_phone = :ownerPhone,
                    forget = :forget, changed_at = :changed, version = :version
                WHERE id = :id AND version = :version - 1"""), loan).update() == 1;
    }

    @Override
    public void deleteLoan(UUID id) {
        jdbc.sql("DELETE FROM sharing.loan " + BY_ID).param(ID, id).update();
    }

    @Override
    public void addProblem(Problem problem) {
        jdbc.sql("INSERT INTO sharing.problem (id, loan_id, reporter_id, body, created_at) "
                        + "VALUES (:id, :loan, :by, :body, :at)")
                .param(ID, problem.id()).param("loan", problem.loanId()).param("by", problem.reporterId())
                .param("body", problem.text()).param("at", at(problem.createdAt())).update();
    }

    @Override
    public Optional<Problem> findProblem(UUID id) {
        return jdbc.sql(PROBLEM + BY_ID).param(ID, id).query(JdbcLoanRepository::readProblem).optional();
    }

    @Override
    public List<Problem> findProblems(Collection<UUID> loanIds) {
        return loanIds.isEmpty() ? List.of()
                : jdbc.sql(PROBLEM + "WHERE loan_id IN (:ids) ORDER BY created_at, id").param(IDS, loanIds)
                .query(JdbcLoanRepository::readProblem).list();
    }

    @Override
    public List<Problem> findOpenProblems() {
        return jdbc.sql(PROBLEM + "WHERE reviewed_at IS NULL ORDER BY created_at, id")
                .query(JdbcLoanRepository::readProblem).list();
    }

    @Override
    public boolean review(Problem problem) {
        return jdbc.sql("UPDATE sharing.problem SET reviewed_by = :by, outcome = :outcome, reviewed_at = :at "
                        + "WHERE id = :id AND reviewed_at IS NULL")
                .param("by", problem.reviewedBy()).param("outcome", problem.outcome())
                .param("at", at(problem.reviewedAt())).param(ID, problem.id()).update() == 1;
    }

    @Override
    public int deleteBefore(Instant ended, Instant forgotten) {
        // It has not ended while a pastor has to talk with them.
        final int loans = jdbc.sql("""
                DELETE FROM sharing.loan l
                WHERE l.status IN ('DECLINED', 'CANCELLED', 'BACK') AND l.changed_at < :ended AND NOT EXISTS (
                    SELECT FROM sharing.problem p WHERE p.loan_id = l.id AND p.reviewed_at IS NULL)""")
                .param("ended", at(ended)).update();
        return loans + jdbc.sql("""
                DELETE FROM sharing.thing t
                WHERE (t.status = 'WITHDRAWN' OR t.changed_at < :forgotten)
                  AND NOT EXISTS (SELECT FROM sharing.loan l WHERE l.thing_id = t.id)""")
                .param("forgotten", at(forgotten)).update();
    }

    @Override
    public void add(SharingEvent event) {
        jdbc.sql("INSERT INTO sharing.sharing_event (subject_id, kind, done_by, done_at) "
                        + "VALUES (:subject, :kind, :by, :at)")
                .param("subject", event.subjectId()).param("kind", event.kind().name())
                .param("by", event.by(), Types.OTHER).param("at", at(event.when())).update();
    }

    private static StatementSpec with(StatementSpec sql, Thing thing) {
        return sql.param(ID, thing.id()).param("title", thing.title())
                .param("details", thing.details(), Types.VARCHAR).param("conditions", thing.conditions())
                .param(STATUS, thing.status().name()).param("reason", thing.reason(), Types.VARCHAR)
                .param("changed", at(thing.changedAt())).param(VERSION, thing.version());
    }

    private static StatementSpec with(StatementSpec sql, Loan loan) {
        return sql.param(ID, loan.id()).param("message", loan.message(), Types.VARCHAR)
                .param(STATUS, loan.status().name()).param("ownerSaid", loan.ownerSaid())
                .param("borrowerSaid", loan.borrowerSaid())
                .param("borrowerPhone", loan.borrowerPhone(), Types.VARCHAR)
                .param("ownerPhone", loan.ownerPhone(), Types.VARCHAR).param("forget", loan.forget())
                .param("changed", at(loan.changedAt())).param(VERSION, loan.version());
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        final OffsetDateTime when = row.getObject(column, OffsetDateTime.class);
        return when == null ? null : when.toInstant();
    }

    private static Thing readThing(ResultSet row, int index) throws SQLException {
        return new Thing(row.getObject(ID, UUID.class), row.getObject("owner_id", UUID.class),
                row.getString("title"), row.getString("details"), row.getString("conditions"),
                Thing.Status.valueOf(row.getString(STATUS)), row.getString("reason"), instant(row, CREATED),
                instant(row, "changed_at"), row.getInt(VERSION));
    }

    private static Loan readLoan(ResultSet row, int index) throws SQLException {
        return new Loan(row.getObject(ID, UUID.class), row.getObject("thing_id", UUID.class),
                row.getObject("borrower_id", UUID.class), row.getObject("first_day", LocalDate.class),
                row.getObject("last_day", LocalDate.class), row.getString("message"),
                Loan.Status.valueOf(row.getString(STATUS)), row.getBoolean("owner_said"),
                row.getBoolean("borrower_said"), row.getString("borrower_phone"), row.getString("owner_phone"),
                row.getBoolean("forget"), instant(row, CREATED), instant(row, "changed_at"), row.getInt(VERSION));
    }

    private static Problem readProblem(ResultSet row, int index) throws SQLException {
        return new Problem(row.getObject(ID, UUID.class), row.getObject("loan_id", UUID.class),
                row.getObject("reporter_id", UUID.class), row.getString("body"), instant(row, CREATED),
                row.getObject("reviewed_by", UUID.class), row.getString("outcome"), instant(row, "reviewed_at"));
    }
}
