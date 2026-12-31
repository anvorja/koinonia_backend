package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** With the user of the application, which cannot erase history by itself. */
class RetentionIntegrationTest extends IntegrationTest {
    private static final UUID WHO = UUID.fromString("0193f000-0000-7000-a000-000000000013");
    private static final UUID OTHER = UUID.fromString("0193f000-0000-7000-a000-000000000010");
    @Autowired
    private JdbcClient api;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM retention.erasure").update();
    }

    @Test
    void aReportWaitsLongerWhenThereWasViolenceAndWhileItsMeasureIsInForce() {
        final int before = due("REPORTS");
        final UUID old = report("FRAUD", "3 years");
        final UUID recent = report("FRAUD", "1 year");
        final UUID violence = report("VIOLENCE", "9 years");
        final UUID oldest = report("MINOR_AT_RISK", "11 years");
        final UUID hidden = report("HARASSMENT", "3 years");
        jdbc.sql("INSERT INTO safety.hidden_profile (account_id, report_id, hidden_at) VALUES (:a, :r, now())")
                .param("a", UUID.randomUUID()).param("r", hidden).update();
        assertThat(due("REPORTS")).isEqualTo(before + 2);
        assertThat(erase("REPORTS", before + 1)).isFalse();
        assertThat(erase("REPORTS", 0)).isFalse();
        assertThat(exists("safety.report", old)).isTrue();
        assertThat(erase("REPORTS", before + 2)).isTrue();
        assertThat(exists("safety.report", old)).isFalse();
        assertThat(exists("safety.report", oldest)).isFalse();
        for (final UUID kept : new UUID[] {recent, violence, hidden}) {
            assertThat(exists("safety.report", kept)).isTrue();
        }
        assertThat(api.sql("SELECT amount FROM retention.erasure").query(Integer.class).single())
                .isEqualTo(before + 2);
        assertThat(erase("REPORTS", 1)).isFalse();
    }

    @Test
    void whoLeftLongAgoIsOnlyANameAndTheDatesOfTheChurch() {
        final UUID left = person("INACTIVE", "6 years");
        final UUID recent = person("INACTIVE", "4 years");
        final UUID member = person("MEMBER", "9 years");
        final int due = due("RECORDS");
        assertThat(erase("RECORDS", due)).isTrue();
        final String kept = "SELECT count(*) FROM people.official_record r JOIN people.official_record_change c "
                + "ON c.record_id = r.id WHERE r.id = :id AND r.email IS NOT NULL AND c.email IS NOT NULL";
        assertThat(jdbc.sql(kept).param("id", left).query(Integer.class).single()).isZero();
        assertThat(jdbc.sql(kept).param("id", recent).query(Integer.class).single()).isPositive();
        assertThat(jdbc.sql(kept).param("id", member).query(Integer.class).single()).isPositive();
        assertThat(jdbc.sql("SELECT count(*) FROM people.official_record WHERE id = :id "
                + "AND legal_name = 'Persona Vieja' AND baptized_on IS NOT NULL AND member_since IS NOT NULL "
                + "AND birth_date IS NULL").param("id", left)
                .query(Integer.class).single()).isOne();
        assertThat(due("RECORDS")).isZero();
    }

    @Test
    void theRestGoesInItsTimeAndWhatIsInForceStays() {
        final UUID invitation = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO access.invitation (id, code_hash, invitee, created_by, created_at, expires_at,
                    used_by, used_at)
                VALUES (:id, CAST(:id AS text), 'Ana', :who, now() - interval '101 days', now() - interval '94 days',
                    :who,
                    now() - interval '100 days')""")
                .param("id", invitation).param("who", WHO).update();
        jdbc.sql("""
                INSERT INTO access.verification_change (id, account_id, previous, current, changed_by,
                    invitation_id, changed_at)
                VALUES (gen_random_uuid(), :other, 'NOT_STARTED', 'VERIFIED', :who, :id,
                    now() - interval '100 days')""")
                .param("id", invitation).param("who", WHO).param("other", OTHER).update();
        jdbc.sql("""
                INSERT INTO people.data_request (id, account_id, kind, message, status, created_at, answer,
                    resolved_by, resolved_at)
                VALUES (gen_random_uuid(), :who, 'CORRECTION', 'x', 'ACCEPTED', now() - interval '3 years', 'x', :who,
                    now() - interval '3 years')""").param("who", WHO).update();
        jdbc.sql("""
                INSERT INTO talents.connection (id, from_id, to_id, talent, message, from_phone, to_phone, status,
                    created_at, closed_at)
                VALUES (gen_random_uuid(), :who, :other, 'x', 'x', false, false, 'ENDED', now() - interval '2 years',
                    now() - interval '13 months')""").param("who", WHO).param("other", OTHER).update();
        final UUID visit = UUID.randomUUID();
        jdbc.sql("INSERT INTO visits.visit (id, account_id, status, created_at, version) VALUES (:id, :who, "
                + "'CANCELLED', now() - interval '3 years', 2)").param("id", visit).param("who", WHO).update();
        jdbc.sql("INSERT INTO visits.visit_event (visit_id, kind, done_by, done_at) VALUES (:id, 'CANCELLED', :who, "
                + "now() - interval '3 years')").param("id", visit).param("who", WHO).update();
        final UUID account = UUID.randomUUID();
        jdbc.sql("INSERT INTO access.account (id, identity_subject, status, verification) VALUES (:id, :subject, "
                + "'SUSPENDED', 'NOT_STARTED')").param("id", account).param("subject", "plazo-" + account).update();
        for (final String[] each : new String[][] {{"SUSPENDED", "8 years"}, {"ACTIVE", "7 years"},
            {"SUSPENDED", "6 years"}}) {
            jdbc.sql("INSERT INTO access.status_change (id, account_id, previous, current, reason, changed_by, "
                    + "changed_at) VALUES (gen_random_uuid(), :id, 'X', :current, 'x', :who, "
                    + "now() - CAST(:ago AS interval))")
                    .param("id", account).param("current", each[0]).param("ago", each[1]).param("who", WHO).update();
        }
        for (final String kind : new String[] {"INVITATIONS", "DATA_REQUESTS", "CONTACTS", "VISITS", "EVIDENCE"}) {
            final int due = due(kind);
            assertThat(due).as(kind).isPositive();
            assertThat(erase(kind, due)).as(kind).isTrue();
            assertThat(due(kind)).as(kind).isZero();
        }
        assertThat(exists("access.invitation", invitation)).isFalse();
        assertThat(exists("visits.visit", visit)).isFalse();
        // They are still suspended: that change is the one in force.
        assertThat(jdbc.sql("SELECT current FROM access.status_change WHERE account_id = :id").param("id", account)
                .query(String.class).single()).isEqualTo("SUSPENDED");
        assertThat(jdbc.sql("SELECT count(*) FROM access.verification_change WHERE account_id = :other "
                + "AND invitation_id IS NULL").param("other", OTHER).query(Integer.class).single()).isPositive();
    }

    private UUID report(String category, String closed) {
        final UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO safety.report (id, reporter_id, category, description, avoid, status, responsible, outcome,
                    answer, created_at, version)
                VALUES (:id, :who, :category, 'Una prueba', 'NOBODY', 'CLOSED', :who, 'NO_MEASURES', 'Listo',
                    now() - interval '12 years', 3)""").param("id", id).param("who", WHO).param("category", category)
                .update();
        jdbc.sql("INSERT INTO safety.report_event (report_id, kind, actor_id, at) VALUES (:id, 'CLOSED', :who, "
                + "now() - CAST(:ago AS interval))").param("id", id).param("who", WHO).param("ago", closed).update();
        return id;
    }

    private UUID person(String membership, String since) {
        final UUID id = UUID.randomUUID();
        final String values = " VALUES (:id, 'Persona Vieja', '1980-01-01', :membership, '2001-01-01', '2002-01-01', "
                + "'a@ejemplo.test', ";
        jdbc.sql("INSERT INTO people.official_record (id, legal_name, birth_date, membership, member_since, "
                + "baptized_on, email, version, updated_at)" + values + "1, now())").param("id", id)
                .param("membership", membership).update();
        jdbc.sql("INSERT INTO people.official_record_change (record_id, legal_name, birth_date, membership, "
                + "member_since, baptized_on, email, version, note, changed_by, changed_at)" + values
                + "1, 'x', :who, now() - CAST(:ago AS interval))").param("id", id).param("membership", membership)
                .param("who", WHO).param("ago", since).update();
        return id;
    }

    private int due(String kind) {
        return api.sql("SELECT retention.due(:kind)").param("kind", kind).query(Integer.class).single();
    }

    private boolean erase(String kind, int amount) {
        return api.sql("SELECT retention.erase(:kind, :amount, :who)").param("kind", kind).param("amount", amount)
                .param("who", WHO).query(Boolean.class).single();
    }

    private boolean exists(String table, UUID id) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM " + table + " WHERE id = :id)").param("id", id)
                .query(Boolean.class).single();
    }
}
