package com.koinonia.emergency.persistence;

import com.koinonia.emergency.model.Bulletin;
import com.koinonia.emergency.model.Emergency;
import com.koinonia.emergency.model.EmergencyEvent;
import com.koinonia.emergency.model.gateways.EmergencyRepository;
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
class JdbcEmergencyRepository implements EmergencyRepository {
    private static final String SELECT = "SELECT * FROM emergency.emergency ";
    private static final String EMERGENCY = "emergency";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcEmergencyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(Emergency emergency) {
        jdbc.sql("""
                INSERT INTO emergency.emergency (id, title, zone, closed_zones, opened_by, opened_at, version)
                VALUES (:id, :title, :zone, :closed, :by, :at, :version)""")
                .param("id", emergency.id()).param("title", emergency.title()).param("zone", emergency.zone())
                .param("closed", emergency.closedZones()).param("by", emergency.openedBy())
                .param("at", at(emergency.openedAt())).param("version", emergency.version()).update();
    }

    @Override
    public boolean update(Emergency emergency) {
        final Emergency.Summary sum = emergency.summary();
        return jdbc.sql("""
                UPDATE emergency.emergency SET closed_zones = :zones, closed_at = :closed, safe = :safe,
                    asked = :asked, helped = :helped, people = :people, offers = :offers, version = :version
                WHERE id = :id AND version = :version - 1""")
                .param("zones", emergency.closedZones())
                .param("closed", emergency.closedAt() == null ? null : at(emergency.closedAt()),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .param("safe", sum == null ? null : sum.safe(), Types.INTEGER)
                .param("asked", sum == null ? null : sum.asked(), Types.INTEGER)
                .param("helped", sum == null ? null : sum.helped(), Types.INTEGER)
                .param("people", sum == null ? null : sum.people(), Types.INTEGER)
                .param("offers", sum == null ? null : sum.offers(), Types.INTEGER)
                .param("version", emergency.version()).param("id", emergency.id()).update() == 1;
    }

    @Override
    public Optional<Emergency> find(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query(JdbcEmergencyRepository::read).optional();
    }

    @Override
    public Optional<Emergency> findForChange(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id FOR UPDATE").param("id", id)
                .query(JdbcEmergencyRepository::read).optional();
    }

    @Override
    public List<Emergency> findAll() {
        return jdbc.sql(SELECT + "ORDER BY (closed_at IS NOT NULL), opened_at DESC, id")
                .query(JdbcEmergencyRepository::read).list();
    }

    @Override
    public void add(Bulletin bulletin) {
        jdbc.sql("""
                INSERT INTO emergency.bulletin (id, emergency_id, body, source, link, written_by, written_at)
                VALUES (:id, :emergency, :body, :source, :link, :by, :at)""")
                .param("id", bulletin.id()).param(EMERGENCY, bulletin.emergencyId()).param("body", bulletin.text())
                .param("source", bulletin.source()).param("link", bulletin.link()).param("by", bulletin.by())
                .param("at", at(bulletin.at())).update();
    }

    @Override
    public List<Bulletin> findBulletins(Collection<UUID> emergencyIds) {
        if (emergencyIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT * FROM emergency.bulletin WHERE emergency_id IN (:ids) ORDER BY written_at DESC, id")
                .param("ids", emergencyIds)
                .query((row, index) -> new Bulletin(row.getObject("id", UUID.class),
                        row.getObject("emergency_id", UUID.class), row.getString("body"), row.getString("source"),
                        row.getString("link"), row.getObject("written_by", UUID.class), instant(row, "written_at")))
                .list();
    }

    @Override
    public List<UUID> findTeam(UUID emergencyId) {
        return jdbc.sql("SELECT account_id FROM emergency.responsible WHERE emergency_id = :emergency "
                + "ORDER BY account_id").param(EMERGENCY, emergencyId).query(UUID.class).list();
    }

    @Override
    public boolean addToTeam(UUID emergencyId, UUID accountId) {
        return jdbc.sql("INSERT INTO emergency.responsible (emergency_id, account_id) VALUES (:emergency, :account) "
                + "ON CONFLICT DO NOTHING").param(EMERGENCY, emergencyId).param(ACCOUNT, accountId).update() == 1;
    }

    @Override
    public boolean removeFromTeam(UUID emergencyId, UUID accountId) {
        return jdbc.sql("DELETE FROM emergency.responsible WHERE emergency_id = :emergency AND account_id = :account")
                .param(EMERGENCY, emergencyId).param(ACCOUNT, accountId).update() == 1;
    }

    @Override
    public void log(EmergencyEvent event) {
        jdbc.sql("INSERT INTO emergency.emergency_event (emergency_id, kind, done_by, done_at) "
                        + "VALUES (:emergency, :kind, :by, :at)")
                .param(EMERGENCY, event.emergencyId()).param("kind", event.kind().name())
                .param("by", event.by(), Types.OTHER).param("at", at(event.when())).update();
    }

    @Override
    public List<UUID> findToErase(Instant closedBefore) {
        return jdbc.sql("""
                SELECT id FROM emergency.emergency e WHERE closed_at < :before AND (
                    EXISTS (SELECT FROM emergency.answer WHERE emergency_id = e.id)
                    OR EXISTS (SELECT FROM emergency.offer WHERE emergency_id = e.id)
                    OR EXISTS (SELECT FROM emergency.mission WHERE emergency_id = e.id)
                    OR EXISTS (SELECT FROM emergency.responsible WHERE emergency_id = e.id))
                ORDER BY id""").param("before", at(closedBefore)).query(UUID.class).list();
    }

    static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    static Instant instant(ResultSet row, String column) throws SQLException {
        final OffsetDateTime when = row.getObject(column, OffsetDateTime.class);
        return when == null ? null : when.toInstant();
    }

    private static Emergency read(ResultSet row, int index) throws SQLException {
        final Instant closed = instant(row, "closed_at");
        return new Emergency(row.getObject("id", UUID.class), row.getString("title"), row.getString("zone"),
                row.getString("closed_zones"), row.getObject("opened_by", UUID.class), instant(row, "opened_at"),
                closed, closed == null ? null : new Emergency.Summary(row.getInt("safe"), row.getInt("asked"),
                        row.getInt("helped"), row.getInt("people"), row.getInt("offers")), row.getInt("version"));
    }
}
