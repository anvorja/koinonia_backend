package com.koinonia.trips.persistence;

import com.koinonia.trips.model.Seat;
import com.koinonia.trips.model.gateways.SeatRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSeatRepository implements SeatRepository {
    private static final String SELECT = "SELECT * FROM trips.seat ";
    private static final String TRIP = "trip";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcSeatRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Seat> find(UUID tripId, UUID accountId) {
        return jdbc.sql(SELECT + "WHERE trip_id = :trip AND account_id = :account").param(TRIP, tripId)
                .param(ACCOUNT, accountId).query(JdbcSeatRepository::read).optional();
    }

    @Override
    public List<Seat> findIn(Collection<UUID> tripIds) {
        return tripIds.isEmpty() ? List.of() : jdbc.sql(SELECT + "WHERE trip_id IN (:ids) AND status <> 'DECLINED' "
                + "ORDER BY changed_at, account_id").param("ids", tripIds).query(JdbcSeatRepository::read).list();
    }

    @Override
    public List<Seat> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account").param(ACCOUNT, accountId)
                .query(JdbcSeatRepository::read).list();
    }

    @Override
    public void save(Seat seat) {
        jdbc.sql("""
                        INSERT INTO trips.seat (trip_id, account_id, places, status, phone, message, changed_at)
                        VALUES (:trip, :account, :places, :status, :phone, :message, :changed)
                        ON CONFLICT (trip_id, account_id) DO UPDATE
                        SET places = excluded.places, status = excluded.status, phone = excluded.phone,
                            message = excluded.message, changed_at = excluded.changed_at
                        """)
                .param(TRIP, seat.tripId()).param(ACCOUNT, seat.accountId()).param("places", seat.places())
                .param("status", seat.status().name()).param("phone", seat.phone(), Types.VARCHAR)
                .param("message", seat.message(), Types.VARCHAR)
                .param("changed", seat.changedAt().atOffset(ZoneOffset.UTC)).update();
    }

    @Override
    public void delete(UUID tripId, UUID accountId) {
        jdbc.sql("DELETE FROM trips.seat WHERE trip_id = :trip AND account_id = :account").param(TRIP, tripId)
                .param(ACCOUNT, accountId).update();
    }

    @Override
    public void forgetTexts(UUID tripId) {
        jdbc.sql("UPDATE trips.seat SET phone = NULL, message = NULL WHERE trip_id = :trip").param(TRIP, tripId)
                .update();
    }

    private static Seat read(ResultSet row, int index) throws SQLException {
        return new Seat(row.getObject("trip_id", UUID.class), row.getObject("account_id", UUID.class),
                row.getInt("places"), Seat.Status.valueOf(row.getString("status")), row.getString("phone"),
                row.getString("message"), row.getObject("changed_at", OffsetDateTime.class).toInstant());
    }
}
