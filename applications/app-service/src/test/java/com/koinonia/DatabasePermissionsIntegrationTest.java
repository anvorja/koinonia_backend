package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** What someone could do with an SQL injection: only what the user of the API may do. */
class DatabasePermissionsIntegrationTest extends IntegrationTest {
    @Autowired
    private JdbcClient api;

    @ParameterizedTest
    @ValueSource(strings = {
        "DELETE FROM welcome.content_change",
        "DELETE FROM welcome.church_change",
        "DELETE FROM welcome.church_text",
        "UPDATE events.event_change SET title = 'x'",
        "UPDATE access.status_change SET reason = 'x'",
        "DELETE FROM access.authenticator_removal",
        "DELETE FROM retention.erasure",
        "DELETE FROM backups.event",
        "UPDATE backups.event SET address = 'x'",
        "INSERT INTO retention.erasure (kind, amount, done_by) VALUES ('x', 1, gen_random_uuid())",
        "UPDATE retention.evidence SET place = 'access.account'",
        "SELECT * FROM retention.due_report",
        "CREATE OR REPLACE FUNCTION retention.due(kind text) RETURNS int LANGUAGE sql AS 'SELECT 1'",
        "DELETE FROM access.verification_change",
        "DELETE FROM people.official_record_change",
        "DELETE FROM people.record_access",
        "UPDATE people.record_export SET reason = 'x'",
        "DELETE FROM people.record_export_person",
        "TRUNCATE privacy.consent_event",
        "UPDATE privacy.policy SET body = 'x'",
        "DELETE FROM safety.report",
        "UPDATE safety.report_event SET note = 'x'",
        "DELETE FROM safety.report_access",
        "DELETE FROM access.account",
        "UPDATE visits.visit_event SET kind = 'x'",
        "DELETE FROM visits.visit",
        "DELETE FROM prayer.prayer_event",
        "DELETE FROM groups.group_event",
        "DELETE FROM groups.home_offer_event",
        "DELETE FROM planner.settings",
        "DELETE FROM volunteers.volunteer_event",
        "DELETE FROM newcomers.welcome_event",
        "DELETE FROM trips.trip_event",
        "DELETE FROM care.care_event",
        "DELETE FROM emergency.emergency",
        "DELETE FROM emergency.emergency_event",
        "UPDATE emergency.bulletin SET body = body",
        "DELETE FROM assistant.settings",
        "UPDATE assistant.settings_change SET open = true",
        "DELETE FROM assistant.key_change",
        "DELETE FROM assistant.spend",
        "DELETE FROM assistant.tally",
        "DELETE FROM assistant.recount",
        "UPDATE assistant.pause SET ends_at = now()",
        "DELETE FROM market.ad_event",
        "UPDATE market.ad_event SET kind = 'x'",
        "DELETE FROM learning.total",
        "UPDATE learning.learning_event SET kind = 'x'",
        "UPDATE learning.seat SET account_id = account_id",
        "DELETE FROM sharing.sharing_event",
        "UPDATE sharing.movement SET change = 1",
        "UPDATE territory.sector_change SET areas = '{}'",
        "DELETE FROM people.official_record",
        "DROP TABLE people.official_record",
        "ALTER TABLE privacy.consent_event DISABLE TRIGGER ALL",
        "CREATE TABLE public.stolen (id int)",
        "SELECT * FROM public.flyway_schema_history",
        "SELECT * FROM pg_authid",
        "SELECT pg_read_file('/etc/passwd')",
        "COPY access.account TO PROGRAM 'cat'",
        "ALTER ROLE koinonia_api SUPERUSER",
        "SET ROLE test",
    })
    void theApiCannot(String attack) {
        assertThatThrownBy(() -> api.sql(attack).update()).rootCause()
                .hasMessageMatching("(?s).*(permission denied|must be|does not exist).*");
    }

    /** A new table has to be listed in afterMigrate__api_permissions.sql, with only what the API needs. */
    @Test
    void everyTableIsListedAndHistoryIsNeverRewritten() {
        assertThat(jdbc.sql("""
                SELECT schemaname || '.' || tablename FROM pg_tables
                WHERE schemaname IN ('access', 'care', 'events', 'family', 'groups', 'nearby', 'newcomers', 'notices',
                                     'people', 'planner', 'prayer',
                                     'privacy', 'safety', 'sharing', 'talents', 'territory',
                                     'trips', 'visits', 'volunteers', 'welcome')
                  AND NOT has_table_privilege('koinonia_api', schemaname || '.' || tablename, 'SELECT')
                """).query(String.class).list()).isEmpty();
        assertThat(jdbc.sql("""
                SELECT schemaname || '.' || tablename FROM pg_tables
                WHERE tablename ~ '_(change|event|access|result)$'
                  AND tablename NOT IN ('temporary_access', 'church_event')
                  AND schemaname IN ('access', 'care', 'events', 'family', 'groups', 'nearby', 'newcomers', 'notices',
                                     'people', 'planner', 'prayer',
                                     'privacy', 'safety', 'sharing', 'talents', 'territory',
                                     'trips', 'visits', 'volunteers', 'welcome')
                  AND has_table_privilege('koinonia_api', schemaname || '.' || tablename, 'UPDATE, DELETE, TRUNCATE')
                """).query(String.class).list()).isEmpty();
    }
}
