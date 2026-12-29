package com.koinonia.learning.persistence;

import com.koinonia.learning.model.Review;
import com.koinonia.learning.model.Seat;
import com.koinonia.learning.model.Workshop;
import com.koinonia.learning.model.WorkshopDetails;
import com.koinonia.learning.model.gateways.WorkshopRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

@Repository
class JdbcWorkshopRepository implements WorkshopRepository {
    private static final String SELECT = "SELECT * FROM learning.workshop ";
    private static final String BY_ID = "WHERE id = :id";
    private static final String ID = "id";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcWorkshopRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(Workshop workshop) {
        written("""
                INSERT INTO learning.workshop (id, host_id, title, about, place, starts_at, ends_at, capacity, minors,
                    status, answer, created_at, version)
                VALUES (:id, :host, :title, :about, :place, :starts, :ends, :capacity, :minors, :status, :answer, :at,
                    :version)""", workshop).param("host", workshop.hostId())
                .param("at", Rows.at(workshop.createdAt())).update();
    }

    @Override
    public boolean update(Workshop workshop) {
        return written("""
                UPDATE learning.workshop SET title = :title, about = :about, place = :place, starts_at = :starts,
                    ends_at = :ends, capacity = :capacity, minors = :minors, status = :status, answer = :answer,
                    version = :version
                WHERE id = :id AND version = :version - 1""", workshop).update() == 1;
    }

    @Override
    public Optional<Workshop> find(UUID id) {
        return jdbc.sql(SELECT + BY_ID).param(ID, id).query(JdbcWorkshopRepository::workshop).optional();
    }

    @Override
    public Optional<Workshop> findForChange(UUID id) {
        return jdbc.sql(SELECT + BY_ID + " FOR UPDATE").param(ID, id).query(JdbcWorkshopRepository::workshop)
                .optional();
    }

    @Override
    public List<Workshop> findCurrent(Instant now) {
        return jdbc.sql(SELECT + "WHERE status IN ('WAITING', 'PUBLISHED') AND ends_at > :now ORDER BY starts_at, id")
                .param("now", LocalDateTime.ofInstant(now, WorkshopDetails.CHURCH))
                .query(JdbcWorkshopRepository::workshop).list();
    }

    @Override
    public List<Workshop> findByHost(UUID hostId) {
        return jdbc.sql(SELECT + "WHERE host_id = :account ORDER BY created_at DESC, id").param(ACCOUNT, hostId)
                .query(JdbcWorkshopRepository::workshop).list();
    }

    @Override
    public List<Seat> findSeats(UUID workshopId) {
        return jdbc.sql("SELECT * FROM learning.seat WHERE workshop_id = :id ORDER BY position").param(ID, workshopId)
                .query(JdbcWorkshopRepository::seat).list();
    }

    @Override
    public List<UUID> findWorkshopsOf(UUID accountId) {
        return jdbc.sql("SELECT DISTINCT workshop_id FROM learning.seat WHERE account_id = :account")
                .param(ACCOUNT, accountId).query(UUID.class).list();
    }

    @Override
    public void add(Seat seat) {
        jdbc.sql("INSERT INTO learning.seat (id, workshop_id, account_id, minor_id, signed_at) "
                        + "VALUES (:id, :workshop, :account, :minor::uuid, :at)")
                .param(ID, seat.id()).param("workshop", seat.workshopId()).param(ACCOUNT, seat.accountId())
                .param("minor", seat.minorId()).param("at", Rows.at(seat.at())).update();
    }

    @Override
    public void removeSeat(UUID id) {
        jdbc.sql("DELETE FROM learning.seat WHERE id = :id").param(ID, id).update();
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM learning.learning_event WHERE subject_id = :id").param(ID, id).update();
        jdbc.sql("DELETE FROM learning.workshop WHERE id = :id").param(ID, id).update();
    }

    @Override
    public int forgetBefore(Instant limit) {
        final LocalDateTime before = LocalDateTime.ofInstant(limit, WorkshopDetails.CHURCH);
        // Those who only waited for a place did not come.
        jdbc.sql("""
                INSERT INTO learning.total (kind, month, amount, people)
                SELECT 'WORKSHOP', date_trunc('month', w.ends_at)::date, count(*), sum(least(w.capacity,
                    (SELECT count(*) FROM learning.seat s WHERE s.workshop_id = w.id)))
                FROM learning.workshop w WHERE w.ends_at < :before AND w.status = 'PUBLISHED' GROUP BY 2
                ON CONFLICT (kind, month) DO UPDATE SET amount = learning.total.amount + excluded.amount,
                    people = learning.total.people + excluded.people""").param("before", before).update();
        final List<UUID> old = jdbc.sql("SELECT id FROM learning.workshop WHERE ends_at < :before")
                .param("before", before).query(UUID.class).list();
        old.forEach(this::delete);
        return old.size();
    }

    private StatementSpec written(String sql, Workshop workshop) {
        final WorkshopDetails details = workshop.details();
        return jdbc.sql(sql).param(ID, workshop.id()).param("title", details.title()).param("about", details.about())
                .param("place", details.place()).param("starts", details.startsAt()).param("ends", details.endsAt())
                .param("capacity", details.capacity()).param("minors", details.minors())
                .param("status", workshop.status().name()).param("answer", workshop.answer())
                .param("version", workshop.version());
    }

    private static Workshop workshop(ResultSet row, int index) throws SQLException {
        return new Workshop(Rows.id(row, ID), Rows.id(row, "host_id"),
                new WorkshopDetails(row.getString("title"), row.getString("about"), row.getString("place"),
                        row.getObject("starts_at", LocalDateTime.class), row.getObject("ends_at", LocalDateTime.class),
                        row.getInt("capacity"), row.getBoolean("minors")),
                Review.valueOf(row.getString("status")), row.getString("answer"), Rows.instant(row, "created_at"),
                row.getInt("version"));
    }

    private static Seat seat(ResultSet row, int index) throws SQLException {
        return new Seat(Rows.id(row, ID), Rows.id(row, "workshop_id"), Rows.id(row, "account_id"),
                Rows.id(row, "minor_id"), Rows.instant(row, "signed_at"));
    }
}
