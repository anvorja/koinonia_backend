package com.koinonia.trips.persistence;

import com.koinonia.trips.model.Trip;
import com.koinonia.trips.model.TripEvent;
import com.koinonia.trips.model.gateways.TripRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTripRepository implements TripRepository {
    private static final String SELECT = "SELECT * FROM trips.trip ";
    private static final String DRIVER = "driver";

    private final JdbcClient jdbc;

    JdbcTripRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Trip> find(UUID id) {
        return findAll(List.of(id)).stream().findFirst();
    }

    @Override
    public Optional<Trip> findForChange(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id FOR UPDATE").param("id", id).query(JdbcTripRepository::read)
                .optional();
    }

    @Override
    public List<Trip> findAll(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : jdbc.sql(SELECT + "WHERE id IN (:ids)").param("ids", ids)
                .query(JdbcTripRepository::read).list();
    }

    @Override
    public List<Trip> findOpen() {
        return jdbc.sql(SELECT + "WHERE status = 'OPEN' ORDER BY leaves_at, id").query(JdbcTripRepository::read)
                .list();
    }

    @Override
    public List<Trip> findByDriver(UUID driverId) {
        return jdbc.sql(SELECT + "WHERE driver_id = :driver ORDER BY leaves_at, id").param(DRIVER, driverId)
                .query(JdbcTripRepository::read).list();
    }

    @Override
    public void add(Trip trip) {
        write("""
                INSERT INTO trips.trip (id, driver_id, event_id, event_title, event_starts_at, event_ends_at, sector,
                                        leaves_at, seats, note, meeting, car, phone, chat, status, ended_why,
                                        created_at, changed_at, version)
                VALUES (:id, :driver, :event, :title, :starts, :ends, :sector, :leaves, :seats, :note, :meeting, :car,
                        :phone, :chat, :status, :why, :created, :changed, :version)
                """, trip);
    }

    /** Neither the driver nor the event change. */
    @Override
    public boolean update(Trip trip) {
        return write("""
                UPDATE trips.trip SET event_title = :title, event_starts_at = :starts, event_ends_at = :ends,
                    sector = :sector, leaves_at = :leaves, seats = :seats, note = :note, meeting = :meeting,
                    car = :car, phone = :phone, chat = :chat, status = :status, ended_why = :why,
                    changed_at = :changed, version = :version
                WHERE id = :id AND version = :version - 1
                """, trip) == 1;
    }

    private int write(String sql, Trip trip) {
        final Trip.Destination event = trip.destination();
        final Trip.Plan plan = trip.plan();
        return jdbc.sql(sql).param("id", trip.id()).param(DRIVER, trip.driverId(), Types.OTHER)
                .param("event", event.eventId()).param("title", event.title()).param("starts", utc(event.startsAt()))
                .param("ends", utc(event.endsAt())).param("sector", plan.sector()).param("leaves", plan.leavesAt())
                .param("seats", plan.seats()).param("note", plan.note(), Types.VARCHAR)
                .param("meeting", plan.meeting(), Types.VARCHAR).param("car", plan.car(), Types.VARCHAR)
                .param("phone", plan.phone(), Types.VARCHAR).param("chat", plan.chat(), Types.VARCHAR)
                .param("status", trip.status().name()).param("why", trip.endedWhy(), Types.VARCHAR)
                .param("created", utc(trip.createdAt())).param("changed", utc(trip.changedAt()))
                .param("version", trip.version()).update();
    }

    @Override
    public void forgetDriver(UUID accountId) {
        jdbc.sql("UPDATE trips.trip SET driver_id = NULL WHERE driver_id = :driver").param(DRIVER, accountId)
                .update();
    }

    @Override
    public int deleteEndedBefore(Instant when) {
        return jdbc.sql("DELETE FROM trips.trip WHERE status <> 'OPEN' AND changed_at < :when")
                .param("when", utc(when)).update();
    }

    @Override
    public void log(TripEvent event) {
        jdbc.sql("""
                        INSERT INTO trips.trip_event (trip_id, account_id, kind, done_by, done_at)
                        VALUES (:trip, :account, :kind, :by, :at)
                        """)
                .param("trip", event.tripId()).param("account", event.accountId(), Types.OTHER)
                .param("kind", event.kind().name()).param("by", event.by(), Types.OTHER)
                .param("at", utc(event.when())).update();
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static Trip read(ResultSet row, int index) throws SQLException {
        return new Trip(row.getObject("id", UUID.class), row.getObject("driver_id", UUID.class),
                new Trip.Destination(row.getObject("event_id", UUID.class), row.getString("event_title"),
                        instant(row, "event_starts_at"), instant(row, "event_ends_at")),
                new Trip.Plan(row.getString("sector"), row.getObject("leaves_at", LocalDateTime.class),
                        row.getInt("seats"), row.getString("note"), row.getString("meeting"), row.getString("car"),
                        row.getString("phone"), row.getString("chat")),
                Trip.Status.valueOf(row.getString("status")), row.getString("ended_why"), instant(row, "created_at"),
                instant(row, "changed_at"), row.getInt("version"));
    }
}
