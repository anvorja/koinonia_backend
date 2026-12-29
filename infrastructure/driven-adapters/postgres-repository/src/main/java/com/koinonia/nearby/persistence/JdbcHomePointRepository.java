package com.koinonia.nearby.persistence;

import com.koinonia.nearby.model.HomePoint;
import com.koinonia.nearby.model.Place;
import com.koinonia.nearby.model.gateways.HomePointRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcHomePointRepository implements HomePointRepository {
    private static final String SELECT =
            "SELECT account_id, latitude, longitude, shown_latitude, shown_longitude, moved_at FROM nearby.home ";

    private final JdbcClient jdbc;

    JdbcHomePointRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<HomePoint> find(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account").param("account", accountId)
                .query(JdbcHomePointRepository::read).optional();
    }

    @Override
    public List<HomePoint> findAll(Collection<UUID> accountIds) {
        return accountIds.isEmpty() ? List.of() : jdbc.sql(SELECT + "WHERE account_id IN (:accounts)")
                .param("accounts", accountIds).query(JdbcHomePointRepository::read).list();
    }

    @Override
    public List<HomePoint> findAll(int limit) {
        return jdbc.sql(SELECT + "ORDER BY account_id LIMIT :limit").param("limit", limit)
                .query(JdbcHomePointRepository::read).list();
    }

    @Override
    public List<HomePoint> findLivingIn(Place.Area area) {
        return within(SELECT + "WHERE latitude BETWEEN :south AND :north AND longitude BETWEEN :west AND :east "
                + "ORDER BY moved_at", area);
    }

    @Override
    public List<HomePoint> findShownIn(Place.Area area) {
        return within(SELECT + "WHERE shown_latitude BETWEEN :south AND :north "
                + "AND shown_longitude BETWEEN :west AND :east", area);
    }

    private List<HomePoint> within(String sql, Place.Area area) {
        return jdbc.sql(sql).param("south", area.south()).param("north", area.north()).param("west", area.west())
                .param("east", area.east()).query(JdbcHomePointRepository::read).list();
    }

    @Override
    public void save(HomePoint point) {
        jdbc.sql("""
                        INSERT INTO nearby.home (account_id, latitude, longitude, shown_latitude, shown_longitude,
                                                 moved_at)
                        VALUES (:account, :latitude, :longitude, :shownLatitude, :shownLongitude, :at)
                        ON CONFLICT (account_id) DO UPDATE SET latitude = excluded.latitude,
                            longitude = excluded.longitude, shown_latitude = excluded.shown_latitude,
                            shown_longitude = excluded.shown_longitude, moved_at = excluded.moved_at
                        """)
                .param("account", point.accountId())
                .param("latitude", point.home().latitude())
                .param("longitude", point.home().longitude())
                .param("shownLatitude", point.shown().latitude())
                .param("shownLongitude", point.shown().longitude())
                .param("at", point.movedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void delete(UUID accountId) {
        jdbc.sql("DELETE FROM nearby.home WHERE account_id = :account").param("account", accountId).update();
    }

    private static HomePoint read(ResultSet row, int index) throws SQLException {
        return new HomePoint(row.getObject("account_id", UUID.class),
                new Place(row.getDouble("latitude"), row.getDouble("longitude")),
                new Place(row.getDouble("shown_latitude"), row.getDouble("shown_longitude")),
                row.getObject("moved_at", OffsetDateTime.class).toInstant());
    }
}
