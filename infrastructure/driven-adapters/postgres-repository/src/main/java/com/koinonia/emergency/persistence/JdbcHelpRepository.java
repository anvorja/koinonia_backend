package com.koinonia.emergency.persistence;

import com.koinonia.emergency.model.Aid;
import com.koinonia.emergency.model.Answer;
import com.koinonia.emergency.model.Mission;
import com.koinonia.emergency.model.Need;
import com.koinonia.emergency.model.Offer;
import com.koinonia.emergency.model.gateways.HelpRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcHelpRepository implements HelpRepository {
    private static final String EMERGENCY = "emergency";
    private static final String ACCOUNT = "account";
    private static final String ONE = "WHERE emergency_id = :emergency AND account_id = :account";
    private static final String ALL = "WHERE emergency_id = :emergency ";
    private static final String ANSWERS = "SELECT * FROM emergency.answer ";
    private static final String OFFERS = "SELECT * FROM emergency.offer ";
    private static final String MISSIONS = "SELECT * FROM emergency.mission ";

    private final JdbcClient jdbc;

    JdbcHelpRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Answer answer) {
        jdbc.sql("""
                INSERT INTO emergency.answer (emergency_id, account_id, needs, people, place, note, helped, answered_at)
                VALUES (:emergency, :account, string_to_array(:needs, ','), :people, :place, :note, :helped, :at)
                ON CONFLICT (emergency_id, account_id) DO UPDATE SET needs = excluded.needs, people = excluded.people,
                    place = excluded.place, note = excluded.note, helped = excluded.helped,
                    answered_at = excluded.answered_at""")
                .param(EMERGENCY, answer.emergencyId()).param(ACCOUNT, answer.accountId())
                .param("needs", joined(answer.needs())).param("people", answer.people())
                .param("place", answer.place()).param("note", answer.note()).param("helped", answer.helped())
                .param("at", JdbcEmergencyRepository.at(answer.at())).update();
    }

    @Override
    public Optional<Answer> findAnswer(UUID emergencyId, UUID accountId) {
        return jdbc.sql(ANSWERS + ONE).param(EMERGENCY, emergencyId).param(ACCOUNT, accountId)
                .query(JdbcHelpRepository::answer).optional();
    }

    @Override
    public List<Answer> findAnswers(UUID emergencyId) {
        return jdbc.sql(ANSWERS + ALL + "ORDER BY answered_at, account_id").param(EMERGENCY, emergencyId)
                .query(JdbcHelpRepository::answer).list();
    }

    @Override
    public void deleteAnswer(UUID emergencyId, UUID accountId) {
        jdbc.sql("DELETE FROM emergency.answer " + ONE).param(EMERGENCY, emergencyId).param(ACCOUNT, accountId)
                .update();
    }

    @Override
    public void save(Offer offer) {
        jdbc.sql("""
                INSERT INTO emergency.offer (emergency_id, account_id, aids, details, offered_at)
                VALUES (:emergency, :account, string_to_array(:aids, ','), :details, :at)
                ON CONFLICT (emergency_id, account_id) DO UPDATE SET aids = excluded.aids,
                    details = excluded.details, offered_at = excluded.offered_at""")
                .param(EMERGENCY, offer.emergencyId()).param(ACCOUNT, offer.accountId())
                .param("aids", joined(offer.aids())).param("details", offer.details())
                .param("at", JdbcEmergencyRepository.at(offer.at())).update();
    }

    @Override
    public Optional<Offer> findOffer(UUID emergencyId, UUID accountId) {
        return jdbc.sql(OFFERS + ONE).param(EMERGENCY, emergencyId).param(ACCOUNT, accountId)
                .query(JdbcHelpRepository::offer).optional();
    }

    @Override
    public List<Offer> findOffers(UUID emergencyId) {
        return jdbc.sql(OFFERS + ALL + "ORDER BY offered_at, account_id").param(EMERGENCY, emergencyId)
                .query(JdbcHelpRepository::offer).list();
    }

    @Override
    public void deleteOffer(UUID emergencyId, UUID accountId) {
        jdbc.sql("DELETE FROM emergency.offer " + ONE).param(EMERGENCY, emergencyId).param(ACCOUNT, accountId)
                .update();
    }

    @Override
    public void add(Mission mission) {
        jdbc.sql("""
                INSERT INTO emergency.mission (id, emergency_id, account_id, helpers, accepted, status, created_at,
                    version)
                VALUES (:id, :emergency, :account, string_to_array(:helpers, ',')::uuid[], '{}', :status, :at,
                    :version)""")
                .param("id", mission.id()).param(EMERGENCY, mission.emergencyId())
                .param(ACCOUNT, mission.accountId()).param("helpers", joined(mission.helpers()))
                .param("status", mission.status().name())
                .param("at", JdbcEmergencyRepository.at(mission.createdAt())).param("version", mission.version())
                .update();
    }

    @Override
    public boolean update(Mission mission) {
        return jdbc.sql("UPDATE emergency.mission SET accepted = string_to_array(:accepted, ',')::uuid[], "
                        + "status = :status, version = :version WHERE id = :id AND version = :version - 1")
                .param("accepted", joined(mission.accepted())).param("status", mission.status().name())
                .param("version", mission.version()).param("id", mission.id()).update() == 1;
    }

    @Override
    public Optional<Mission> findMission(UUID id) {
        return jdbc.sql(MISSIONS + "WHERE id = :id").param("id", id).query(JdbcHelpRepository::mission).optional();
    }

    @Override
    public List<Mission> findMissions(UUID emergencyId) {
        return jdbc.sql(MISSIONS + ALL + "ORDER BY created_at, id").param(EMERGENCY, emergencyId)
                .query(JdbcHelpRepository::mission).list();
    }

    @Override
    public List<Mission> findOpenMissionsOf(UUID helperId) {
        return jdbc.sql(MISSIONS + "WHERE status = 'OPEN' AND :account = ANY (helpers) ORDER BY created_at, id")
                .param(ACCOUNT, helperId).query(JdbcHelpRepository::mission).list();
    }

    @Override
    public void erase(UUID emergencyId) {
        for (final String table : List.of("mission", "answer", "offer", "responsible")) {
            jdbc.sql("DELETE FROM emergency." + table + " WHERE emergency_id = :emergency")
                    .param(EMERGENCY, emergencyId).update();
        }
    }

    @Override
    public void eraseAccount(UUID accountId) {
        jdbc.sql("DELETE FROM emergency.mission WHERE account_id = :account OR :account = ANY (helpers)")
                .param(ACCOUNT, accountId).update();
        for (final String table : List.of("answer", "offer", "responsible")) {
            jdbc.sql("DELETE FROM emergency." + table + " WHERE account_id = :account")
                    .param(ACCOUNT, accountId).update();
        }
    }

    @Override
    public List<UUID> findEmergenciesOf(UUID accountId) {
        return jdbc.sql("""
                SELECT emergency_id FROM emergency.answer WHERE account_id = :account
                UNION SELECT emergency_id FROM emergency.offer WHERE account_id = :account
                UNION SELECT emergency_id FROM emergency.mission
                WHERE account_id = :account OR :account = ANY (helpers)""")
                .param(ACCOUNT, accountId).query(UUID.class).list();
    }

    private static String joined(Collection<?> values) {
        return values.stream().map(Object::toString).sorted().collect(Collectors.joining(","));
    }

    private static List<String> names(ResultSet row, String column) throws SQLException {
        return Arrays.asList((String[]) row.getArray(column).getArray());
    }

    private static List<UUID> ids(ResultSet row, String column) throws SQLException {
        return List.of((UUID[]) row.getArray(column).getArray());
    }

    private static UUID id(ResultSet row, String column) throws SQLException {
        return row.getObject(column, UUID.class);
    }

    private static Answer answer(ResultSet row, int index) throws SQLException {
        return new Answer(id(row, "emergency_id"), id(row, "account_id"),
                names(row, "needs").stream().map(Need::valueOf).collect(Collectors.toSet()), row.getInt("people"),
                row.getString("place"), row.getString("note"), row.getBoolean("helped"),
                JdbcEmergencyRepository.instant(row, "answered_at"));
    }

    private static Offer offer(ResultSet row, int index) throws SQLException {
        return new Offer(id(row, "emergency_id"), id(row, "account_id"),
                names(row, "aids").stream().map(Aid::valueOf).collect(Collectors.toSet()), row.getString("details"),
                JdbcEmergencyRepository.instant(row, "offered_at"));
    }

    private static Mission mission(ResultSet row, int index) throws SQLException {
        return new Mission(id(row, "id"), id(row, "emergency_id"), id(row, "account_id"), ids(row, "helpers"),
                Set.copyOf(ids(row, "accepted")), Mission.Status.valueOf(row.getString("status")),
                JdbcEmergencyRepository.instant(row, "created_at"), row.getInt("version"));
    }
}
