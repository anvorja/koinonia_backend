package com.koinonia.groups.persistence;

import com.koinonia.groups.Rhythm;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupEvent;
import com.koinonia.groups.model.GroupStatus;
import com.koinonia.groups.model.gateways.GroupRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcGroupRepository implements GroupRepository {
    private static final String SELECT = "SELECT * FROM groups.church_group ";

    private final JdbcClient jdbc;

    JdbcGroupRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Group> find(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query(JdbcGroupRepository::read).optional();
    }

    @Override
    public Optional<Group> findForChange(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id FOR UPDATE").param("id", id).query(JdbcGroupRepository::read)
                .optional();
    }

    @Override
    public List<Group> findAll(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of()
                : jdbc.sql(SELECT + "WHERE id IN (:ids)").param("ids", ids).query(JdbcGroupRepository::read).list();
    }

    @Override
    public List<Group> findOfficial() {
        return withStatus(GroupStatus.OFFICIAL);
    }

    @Override
    public List<Group> findProposed() {
        return withStatus(GroupStatus.PROPOSED);
    }

    private List<Group> withStatus(GroupStatus status) {
        return jdbc.sql(SELECT + "WHERE status = :status ORDER BY created_at, id").param("status", status.name())
                .query(JdbcGroupRepository::read).list();
    }

    @Override
    public List<Group> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE proposed_by = :account OR host_id = :account ORDER BY created_at, id")
                .param("account", accountId).query(JdbcGroupRepository::read).list();
    }

    @Override
    public void add(Group group) {
        write("""
                INSERT INTO groups.church_group (id, proposed_by, name, about, zone, day, starts_at, capacity,
                                                 rhythm, host_id,
                                                 host_agreed, place, status, note, paused_why, chat, created_at,
                                                 changed_at, version)
                VALUES (:id, :proposedBy, :name, :about, :zone, :day, :time, :capacity, :rhythm, :host, :agreed, :place,
                        :status, :note, :paused, :chat, :created, :changed, :version)
                """, group);
    }

    @Override
    public boolean update(Group group) {
        return write("""
                UPDATE groups.church_group SET proposed_by = :proposedBy, name = :name, about = :about, zone = :zone,
                    day = :day, starts_at = :time, capacity = :capacity, rhythm = :rhythm,
                    host_id = :host, host_agreed = :agreed,
                    place = :place, status = :status, note = :note, paused_why = :paused, chat = :chat,
                    created_at = :created, changed_at = :changed, version = :version
                WHERE id = :id AND version = :version - 1
                """, group) == 1;
    }

    private int write(String sql, Group group) {
        final Group.Details details = group.details();
        return jdbc.sql(sql).param("id", group.id()).param("proposedBy", group.proposedBy(), Types.OTHER)
                .param("name", details.name()).param("about", details.about()).param("zone", details.zone())
                .param("day", details.day().name()).param("time", details.time())
                .param("capacity", details.capacity()).param("rhythm", details.rhythm().name())
                .param("host", group.hostId(), Types.OTHER)
                .param("agreed", group.hostAgreed()).param("place", group.place(), Types.VARCHAR)
                .param("status", group.status().name()).param("note", group.note(), Types.VARCHAR)
                .param("paused", group.pausedWhy(), Types.VARCHAR).param("chat", group.chat(), Types.VARCHAR)
                .param("created", utc(group.createdAt())).param("changed", utc(group.changedAt()))
                .param("version", group.version()).update();
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM groups.church_group WHERE id = :id").param("id", id).update();
    }

    @Override
    public int deleteRejectedBefore(Instant when) {
        return jdbc.sql("DELETE FROM groups.church_group WHERE status = 'REJECTED' AND changed_at < :when")
                .param("when", utc(when)).update();
    }

    @Override
    public void log(GroupEvent event) {
        jdbc.sql("INSERT INTO groups.group_event (group_id, kind, done_by, done_at) VALUES (:group, :kind, :by, :at)")
                .param("group", event.groupId()).param("kind", event.kind().name()).param("by", event.by())
                .param("at", utc(event.when())).update();
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }

    private static Group read(ResultSet row, int index) throws SQLException {
        return new Group(row.getObject("id", UUID.class), row.getObject("proposed_by", UUID.class),
                new Group.Details(row.getString("name"), row.getString("about"), row.getString("zone"),
                        DayOfWeek.valueOf(row.getString("day")), row.getObject("starts_at", LocalTime.class),
                        row.getInt("capacity"), Rhythm.valueOf(row.getString("rhythm"))),
                row.getObject("host_id", UUID.class), row.getBoolean("host_agreed"), row.getString("place"),
                GroupStatus.valueOf(row.getString("status")), row.getString("note"),
                row.getString("paused_why"), row.getString("chat"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                row.getObject("changed_at", OffsetDateTime.class).toInstant(), row.getInt("version"));
    }
}
