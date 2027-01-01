-- Flyway runs this after every start. The API signs in with its own user, which can only do what is listed here:
-- even with an SQL injection nobody could rewrite the history, change a table or read anything outside these schemas.
-- A new table stays out of reach until it is added below.
DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'koinonia_api') THEN
        CREATE ROLE koinonia_api;
    END IF;
    EXECUTE format('ALTER ROLE koinonia_api LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION PASSWORD %L',
                   '${api-password}');
END;
$$;
ALTER ROLE koinonia_api SET statement_timeout = '20s';
ALTER ROLE koinonia_api SET idle_in_transaction_session_timeout = '60s';

REVOKE CREATE ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON ALL TABLES IN SCHEMA public, access, assistant, care, emergency, events, family, groups, learning, market, nearby, newcomers, notices, people, planner, prayer, privacy, retention, safety, sharing, talents, territory, trips, visits, volunteers, welcome FROM koinonia_api;
GRANT USAGE ON SCHEMA access, assistant, backups, care, emergency, events, family, groups, learning, market, nearby, newcomers, notices, people, planner, prayer, privacy, retention, safety, sharing, talents, territory, trips, visits, volunteers, welcome TO koinonia_api;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA access, assistant, backups, care, emergency, events, family, groups, learning, market, nearby, newcomers, notices, people, planner, prayer, privacy, retention, safety, sharing, talents, territory, trips, visits, volunteers, welcome TO koinonia_api;

-- Published by the church, outside the application.
GRANT SELECT ON privacy.policy TO koinonia_api;

-- History and evidence: they are written once.
GRANT SELECT, INSERT ON access.authenticator_removal, access.status_change, access.verification_change, people.official_record_change,
    people.record_access, people.record_export, people.record_export_person, people.import_result, privacy.consent_event, events.event_change,
    safety.report_event, safety.report_access, family.minor_event, visits.visit_event,
    talents.talent_review, prayer.prayer_event, groups.group_event, groups.home_offer_event, volunteers.volunteer_event,
    newcomers.welcome_event, territory.sector_change, trips.trip_event, care.care_event, emergency.bulletin, emergency.emergency_event, sharing.movement, sharing.sharing_event, welcome.content_change, welcome.church_change TO koinonia_api;

GRANT SELECT, INSERT, UPDATE ON access.account, access.attempt, access.invitation, access.role_assignment,
    access.scope, people.data_request, people.import_job, people.official_record,
    emergency.emergency, safety.report, visits.visit, welcome.content, welcome.church_text TO koinonia_api;

-- Temporary, drafts, or erased when the person asks for it.
GRANT SELECT, INSERT, UPDATE, DELETE ON market.ad, market.application, learning.workshop, learning.mentor, learning.mentoring, emergency.answer, emergency.mission, emergency.offer, emergency.responsible, care.care_case, care.incident, care.visit, access.temporary_access, access.web_session, access.web_session_attributes,
    people.declaration, people.import_row, people.personal_data, events.church_event, events.sign_up,
    safety.block, safety.hidden_profile, sharing.delivery, sharing.delivery_line, sharing.gift, sharing.kit, sharing.kit_part, sharing.loan, sharing.lot, sharing.need, sharing.problem,
    sharing.supply_offer, sharing.thing, sharing.wanted, family.home, family.home_member, family.home_stay, family.minor, family.tie, nearby.home, newcomers.welcome,
    groups.attendance, groups.church_group, groups.home_offer, groups.interest, groups.meeting, groups.membership, planner.home_call,
    notices.device, notices.notice, notices.silenced_topic, prayer.prayer, prayer.reminder, prayer.saved,
    talents.connection, talents.talent, trips.seat, trips.trip, volunteers.candidacy, volunteers.clearance, volunteers.opportunity,
    welcome.draft, welcome.office_hour, welcome.office_closure TO koinonia_api;

GRANT SELECT, INSERT, DELETE ON access.super_admin_viewer TO koinonia_api;

-- Erased with what they are about. A seat never changes hands.
GRANT SELECT, INSERT, DELETE ON learning.seat, learning.learning_event TO koinonia_api;
-- Only quantities, which grow.
GRANT SELECT, INSERT, UPDATE ON learning.total TO koinonia_api;

-- Erased with the ad.
GRANT SELECT, INSERT ON market.ad_event TO koinonia_api;

-- The assistant.
GRANT SELECT, UPDATE ON assistant.settings, planner.settings TO koinonia_api;
GRANT SELECT, INSERT ON assistant.settings_change, assistant.key_change TO koinonia_api;
GRANT SELECT, INSERT, UPDATE ON assistant.spend, assistant.tally TO koinonia_api;
GRANT SELECT, INSERT, DELETE ON assistant.pause, assistant.turn TO koinonia_api;
GRANT SELECT, INSERT, UPDATE, DELETE ON assistant.strike, assistant.quota TO koinonia_api;
GRANT SELECT, INSERT, UPDATE, DELETE ON assistant.request, assistant.trial, assistant.trial_turn TO koinonia_api;
GRANT SELECT, INSERT ON assistant.recount TO koinonia_api;

-- What reached its time. The functions decide what that is: see V79.
REVOKE ALL ON ALL FUNCTIONS IN SCHEMA retention FROM koinonia_api;
GRANT EXECUTE ON FUNCTION retention.due(text), retention.erase(text, int, uuid) TO koinonia_api;
GRANT SELECT ON retention.erasure TO koinonia_api;
GRANT SELECT, INSERT, UPDATE ON retention.reminder TO koinonia_api;

-- The evidence is written once.
GRANT SELECT, INSERT, UPDATE, DELETE ON backups.device, backups.challenge, backups.permit,
    backups.request TO koinonia_api;
GRANT SELECT, INSERT ON backups.event TO koinonia_api;
