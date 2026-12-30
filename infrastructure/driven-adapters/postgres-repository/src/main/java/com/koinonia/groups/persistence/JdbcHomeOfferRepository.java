package com.koinonia.groups.persistence;

import com.koinonia.groups.Rhythm;
import com.koinonia.groups.model.HomeOffer;
import com.koinonia.groups.model.HomeOfferEvent;
import com.koinonia.groups.model.gateways.HomeOfferRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcHomeOfferRepository implements HomeOfferRepository {
    private static final String SELECT = "SELECT * FROM groups.home_offer ";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcHomeOfferRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<HomeOffer> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account").param(ACCOUNT, accountId)
                .query(JdbcHomeOfferRepository::read).optional();
    }

    @Override
    public Optional<HomeOffer> findForChange(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id FOR UPDATE").param("id", id).query(JdbcHomeOfferRepository::read)
                .optional();
    }

    @Override
    public List<HomeOffer> findAll() {
        return jdbc.sql(SELECT + "ORDER BY created_at, id").query(JdbcHomeOfferRepository::read).list();
    }

    @Override
    public void add(HomeOffer offer) {
        write("""
                INSERT INTO groups.home_offer (id, account_id, availability, capacity, days, starts_at, ends_at,
                    frequency, rest_week, children, parking, way_in, first_day, last_day, status, paused, note,
                    created_at, changed_at, version)
                VALUES (:id, :account, :availability, :capacity, string_to_array(:days, ','), :from, :until,
                    :frequency, :rest, :children, :parking, :access, :firstDay, :lastDay, :status, :paused, :note,
                    :created, :changed, :version)""", offer);
    }

    @Override
    public boolean update(HomeOffer offer) {
        return write("""
                UPDATE groups.home_offer SET availability = :availability, capacity = :capacity,
                    days = string_to_array(:days, ','), starts_at = :from, ends_at = :until, frequency = :frequency,
                    rest_week = :rest, children = :children, parking = :parking, way_in = :access,
                    first_day = :firstDay, last_day = :lastDay, status = :status, paused = :paused, note = :note,
                    created_at = :created, changed_at = :changed, version = :version
                WHERE id = :id AND account_id = :account AND version = :version - 1""", offer) == 1;
    }

    private int write(String sql, HomeOffer offer) {
        final HomeOffer.Terms terms = offer.terms();
        return jdbc.sql(sql).param("id", offer.id()).param(ACCOUNT, offer.accountId())
                .param("availability", terms.availability().name()).param("capacity", terms.capacity())
                .param("days", terms.days().stream().sorted().map(DayOfWeek::name).collect(Collectors.joining(",")))
                .param("from", terms.from()).param("until", terms.until())
                .param("frequency", terms.frequency().name()).param("rest", terms.restWeek())
                .param("children", terms.children()).param("parking", terms.parking())
                .param("access", terms.access().name()).param("firstDay", terms.firstDay(), Types.DATE)
                .param("lastDay", terms.lastDay(), Types.DATE).param("status", offer.status().name())
                .param("paused", offer.paused()).param("note", offer.note(), Types.VARCHAR)
                .param("created", utc(offer.createdAt())).param("changed", utc(offer.changedAt()))
                .param("version", offer.version()).update();
    }

    @Override
    public void deleteByAccount(UUID accountId) {
        jdbc.sql("DELETE FROM groups.home_offer WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public int deleteEndedBefore(LocalDate day) {
        return jdbc.sql("DELETE FROM groups.home_offer WHERE last_day < :day").param("day", day).update();
    }

    @Override
    public void log(HomeOfferEvent event) {
        jdbc.sql("INSERT INTO groups.home_offer_event (offer_id, kind, done_by, done_at) "
                        + "VALUES (:offer, :kind, :by, :at)")
                .param("offer", event.offerId()).param("kind", event.kind().name()).param("by", event.by())
                .param("at", utc(event.when())).update();
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }

    private static HomeOffer read(ResultSet row, int index) throws SQLException {
        final String[] days = (String[]) row.getArray("days").getArray();
        final HomeOffer.Terms terms = new HomeOffer.Terms(
                HomeOffer.Availability.valueOf(row.getString("availability")), row.getInt("capacity"),
                Arrays.stream(days).map(DayOfWeek::valueOf).collect(Collectors.toSet()),
                row.getObject("starts_at", LocalTime.class), row.getObject("ends_at", LocalTime.class),
                Rhythm.valueOf(row.getString("frequency")), row.getBoolean("rest_week"),
                row.getBoolean("children"), row.getBoolean("parking"),
                HomeOffer.Access.valueOf(row.getString("way_in")), row.getObject("first_day", LocalDate.class),
                row.getObject("last_day", LocalDate.class));
        return new HomeOffer(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class), terms,
                HomeOffer.Status.valueOf(row.getString("status")), row.getBoolean("paused"), row.getString("note"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                row.getObject("changed_at", OffsetDateTime.class).toInstant(), row.getInt("version"));
    }
}
