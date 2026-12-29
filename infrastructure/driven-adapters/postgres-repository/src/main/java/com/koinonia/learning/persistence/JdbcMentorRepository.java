package com.koinonia.learning.persistence;

import com.koinonia.learning.model.Area;
import com.koinonia.learning.model.Mentor;
import com.koinonia.learning.model.Mentoring;
import com.koinonia.learning.model.Review;
import com.koinonia.learning.model.gateways.MentorRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcMentorRepository implements MentorRepository {
    private static final String MENTORS = "SELECT * FROM learning.mentor ";
    private static final String MENTORINGS = "SELECT * FROM learning.mentoring ";
    private static final String BY_ACCOUNT = "WHERE account_id = :account";
    private static final String OF_BOTH = "WHERE mentor_id = :account OR account_id = :account";
    private static final String ACCOUNT = "account";
    private static final String ID = "id";
    private static final String STATUS = "status";
    private static final String VERSION = "version";

    private final JdbcClient jdbc;

    JdbcMentorRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean save(Mentor mentor) {
        return jdbc.sql("""
                INSERT INTO learning.mentor (account_id, areas, about, places, minors, status, answer, created_at,
                    version)
                VALUES (:account, string_to_array(:areas, ','), :about, :places, :minors, :status, :answer, :at,
                    :version)
                ON CONFLICT (account_id) DO UPDATE SET areas = excluded.areas, about = excluded.about,
                    places = excluded.places, minors = excluded.minors, status = excluded.status,
                    answer = excluded.answer, created_at = excluded.created_at, version = excluded.version
                WHERE learning.mentor.version = excluded.version - 1""")
                .param(ACCOUNT, mentor.accountId())
                .param("areas", mentor.areas().stream().map(Area::name).sorted().collect(Collectors.joining(",")))
                .param("about", mentor.about()).param("places", mentor.places()).param("minors", mentor.minors())
                .param(STATUS, mentor.status().name()).param("answer", mentor.answer())
                .param("at", Rows.at(mentor.createdAt())).param(VERSION, mentor.version()).update() == 1;
    }

    @Override
    public Optional<Mentor> find(UUID accountId) {
        return jdbc.sql(MENTORS + BY_ACCOUNT).param(ACCOUNT, accountId).query(JdbcMentorRepository::mentor).optional();
    }

    @Override
    public Optional<Mentor> findForChange(UUID accountId) {
        return jdbc.sql(MENTORS + BY_ACCOUNT + " FOR UPDATE").param(ACCOUNT, accountId)
                .query(JdbcMentorRepository::mentor).optional();
    }

    @Override
    public List<Mentor> findAll() {
        return jdbc.sql(MENTORS + "ORDER BY created_at, account_id").query(JdbcMentorRepository::mentor).list();
    }

    @Override
    public void delete(UUID accountId) {
        jdbc.sql("DELETE FROM learning.learning_event WHERE subject_id = :account").param(ACCOUNT, accountId).update();
        jdbc.sql("DELETE FROM learning.mentor WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public void add(Mentoring mentoring) {
        jdbc.sql("""
                INSERT INTO learning.mentoring (id, mentor_id, account_id, minor_id, topic, weeks, status, mentor_phone,
                    asker_phone, created_at, version)
                VALUES (:id, :mentor, :account, :minor::uuid, :topic, :weeks, :status, :mentorPhone, :askerPhone, :at,
                    :version)""")
                .param(ID, mentoring.id()).param("mentor", mentoring.mentorId())
                .param(ACCOUNT, mentoring.accountId()).param("minor", mentoring.minorId())
                .param("topic", mentoring.topic()).param("weeks", mentoring.weeks())
                .param(STATUS, mentoring.status().name()).param("mentorPhone", mentoring.mentorPhone())
                .param("askerPhone", mentoring.askerPhone()).param("at", Rows.at(mentoring.createdAt()))
                .param(VERSION, mentoring.version()).update();
    }

    @Override
    public boolean update(Mentoring mentoring) {
        return jdbc.sql("""
                UPDATE learning.mentoring SET topic = :topic, weeks = :weeks, status = :status,
                    mentor_phone = :mentorPhone, asker_phone = :askerPhone, ends_on = :endsOn::date,
                    closed_at = :closed::timestamptz, version = :version
                WHERE id = :id AND version = :version - 1""")
                .param("topic", mentoring.topic()).param("weeks", mentoring.weeks())
                .param(STATUS, mentoring.status().name()).param("mentorPhone", mentoring.mentorPhone())
                .param("askerPhone", mentoring.askerPhone()).param("endsOn", mentoring.endsOn())
                .param("closed", Rows.at(mentoring.closedAt())).param(VERSION, mentoring.version())
                .param(ID, mentoring.id()).update() == 1;
    }

    @Override
    public Optional<Mentoring> findMentoring(UUID id) {
        return jdbc.sql(MENTORINGS + "WHERE id = :id").param(ID, id).query(JdbcMentorRepository::mentoring).optional();
    }

    @Override
    public List<Mentoring> findMentoringsOf(UUID accountId) {
        return jdbc.sql(MENTORINGS + OF_BOTH + " ORDER BY created_at DESC, id").param(ACCOUNT, accountId)
                .query(JdbcMentorRepository::mentoring).list();
    }

    @Override
    public List<Mentoring> findOpenMentorings() {
        return jdbc.sql(MENTORINGS + "WHERE closed_at IS NULL ORDER BY created_at, id")
                .query(JdbcMentorRepository::mentoring).list();
    }

    @Override
    public void deleteMentoringsOf(UUID accountId) {
        jdbc.sql("DELETE FROM learning.learning_event WHERE subject_id IN (SELECT id FROM learning.mentoring "
                + OF_BOTH + ")").param(ACCOUNT, accountId).update();
        jdbc.sql("DELETE FROM learning.mentoring " + OF_BOTH).param(ACCOUNT, accountId).update();
    }

    @Override
    public int forgetBefore(Instant limit) {
        jdbc.sql("""
                INSERT INTO learning.total (kind, month, amount, people)
                SELECT 'MENTORING', date_trunc('month', closed_at AT TIME ZONE 'America/Bogota')::date, count(*),
                    count(DISTINCT coalesce(minor_id, account_id))
                FROM learning.mentoring WHERE closed_at < :limit AND status = 'ENDED' GROUP BY 2
                ON CONFLICT (kind, month) DO UPDATE SET amount = learning.total.amount + excluded.amount,
                    people = learning.total.people + excluded.people""").param("limit", Rows.at(limit)).update();
        jdbc.sql("DELETE FROM learning.learning_event WHERE subject_id IN "
                + "(SELECT id FROM learning.mentoring WHERE closed_at < :limit)").param("limit", Rows.at(limit))
                .update();
        return jdbc.sql("DELETE FROM learning.mentoring WHERE closed_at < :limit").param("limit", Rows.at(limit))
                .update();
    }

    private static Mentor mentor(ResultSet row, int index) throws SQLException {
        return new Mentor(Rows.id(row, "account_id"), Arrays.stream((String[]) row.getArray("areas").getArray())
                .map(Area::valueOf).collect(Collectors.toSet()), row.getString("about"), row.getInt("places"),
                row.getBoolean("minors"), Review.valueOf(row.getString(STATUS)), row.getString("answer"),
                Rows.instant(row, "created_at"), row.getInt(VERSION));
    }

    private static Mentoring mentoring(ResultSet row, int index) throws SQLException {
        return new Mentoring(Rows.id(row, ID), Rows.id(row, "mentor_id"), Rows.id(row, "account_id"),
                Rows.id(row, "minor_id"), row.getString("topic"), row.getInt("weeks"),
                Mentoring.Status.valueOf(row.getString(STATUS)), row.getBoolean("mentor_phone"),
                row.getBoolean("asker_phone"), Rows.instant(row, "created_at"),
                row.getObject("ends_on", LocalDate.class), Rows.instant(row, "closed_at"), row.getInt(VERSION));
    }
}
