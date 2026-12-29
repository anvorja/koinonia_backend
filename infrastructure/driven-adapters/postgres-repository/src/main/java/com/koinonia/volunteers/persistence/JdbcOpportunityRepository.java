package com.koinonia.volunteers.persistence;

import com.koinonia.volunteers.model.Opportunity;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.VolunteerEvent;
import com.koinonia.volunteers.model.gateways.OpportunityRepository;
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
import org.springframework.stereotype.Repository;

@Repository
class JdbcOpportunityRepository implements OpportunityRepository {
    private static final String SELECT = "SELECT * FROM volunteers.opportunity ";

    private final JdbcClient jdbc;

    JdbcOpportunityRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Opportunity> findForChange(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id FOR UPDATE").param("id", id).query(JdbcOpportunityRepository::read)
                .optional();
    }

    @Override
    public List<Opportunity> findAll(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : jdbc.sql(SELECT + "WHERE id IN (:ids)").param("ids", ids)
                .query(JdbcOpportunityRepository::read).list();
    }

    @Override
    public List<Opportunity> findOpen() {
        return jdbc.sql(SELECT + "WHERE status = 'OPEN' ORDER BY created_at DESC, id")
                .query(JdbcOpportunityRepository::read).list();
    }

    @Override
    public List<Opportunity> findByMinistries(Collection<UUID> ministryIds) {
        return ministryIds.isEmpty() ? List.of()
                : jdbc.sql(SELECT + "WHERE ministry_id IN (:ids) ORDER BY created_at DESC, id")
                        .param("ids", ministryIds).query(JdbcOpportunityRepository::read).list();
    }

    @Override
    public void add(Opportunity opportunity) {
        write("""
                INSERT INTO volunteers.opportunity (id, ministry_id, risk, title, tasks, needs, schedule, place,
                                                    capacity, offers_until, chat, status, ended_why, created_at,
                                                    changed_at, version)
                VALUES (:id, :ministry, :risk, :title, :tasks, :needs, :schedule, :place, :capacity, :until, :chat,
                        :status, :why, :created, :changed, :version)
                """, opportunity);
    }

    /** Neither the ministry nor the risk change. */
    @Override
    public boolean update(Opportunity opportunity) {
        return write("""
                UPDATE volunteers.opportunity SET title = :title, tasks = :tasks, needs = :needs,
                    schedule = :schedule, place = :place, capacity = :capacity, offers_until = :until, chat = :chat,
                    status = :status, ended_why = :why, changed_at = :changed, version = :version
                WHERE id = :id AND version = :version - 1
                """, opportunity) == 1;
    }

    private int write(String sql, Opportunity opportunity) {
        final Opportunity.Details details = opportunity.details();
        return jdbc.sql(sql).param("id", opportunity.id()).param("ministry", opportunity.ministryId())
                .param("risk", opportunity.risk().name()).param("title", details.title())
                .param("tasks", details.tasks()).param("needs", details.needs(), Types.VARCHAR)
                .param("schedule", details.schedule()).param("place", details.place())
                .param("capacity", details.capacity()).param("until", details.until())
                .param("chat", details.chat(), Types.VARCHAR).param("status", opportunity.status().name())
                .param("why", opportunity.endedWhy(), Types.VARCHAR).param("created", utc(opportunity.createdAt()))
                .param("changed", utc(opportunity.changedAt())).param("version", opportunity.version()).update();
    }

    @Override
    public int delete(Collection<UUID> ids) {
        return ids.isEmpty() ? 0
                : jdbc.sql("DELETE FROM volunteers.opportunity WHERE id IN (:ids)").param("ids", ids).update();
    }

    @Override
    public int deleteEndedBefore(Instant when) {
        return jdbc.sql("DELETE FROM volunteers.opportunity WHERE status <> 'OPEN' AND changed_at < :when")
                .param("when", utc(when)).update();
    }

    @Override
    public void log(VolunteerEvent event) {
        jdbc.sql("""
                        INSERT INTO volunteers.volunteer_event (opportunity_id, account_id, risk, kind, done_by,
                                                                done_at)
                        VALUES (:opportunity, :account, :risk, :kind, :by, :at)
                        """)
                .param("opportunity", event.opportunityId(), Types.OTHER)
                .param("account", event.accountId(), Types.OTHER).param("risk", event.risk().name())
                .param("kind", event.kind().name()).param("by", event.by()).param("at", utc(event.when())).update();
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }

    private static Opportunity read(ResultSet row, int index) throws SQLException {
        return new Opportunity(row.getObject("id", UUID.class), row.getObject("ministry_id", UUID.class),
                Risk.valueOf(row.getString("risk")),
                new Opportunity.Details(row.getString("title"), row.getString("tasks"), row.getString("needs"),
                        row.getString("schedule"), row.getString("place"), row.getInt("capacity"),
                        row.getObject("offers_until", LocalDate.class), row.getString("chat")),
                Opportunity.Status.valueOf(row.getString("status")), row.getString("ended_why"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                row.getObject("changed_at", OffsetDateTime.class).toInstant(), row.getInt("version"));
    }
}
