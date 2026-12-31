-- How long things are kept, approved by the lawyer of the church on 2026-12-31. Nothing is erased by itself: the
-- super administrator is told, looks at the quantities and accepts.
--
-- The API cannot erase history. It may only call these functions, which belong to the owner of the tables and decide by
-- themselves what is due: not even with the API in the wrong hands could anyone erase something recent.
CREATE SCHEMA retention;

-- Evidence of each time. Written once.
CREATE TABLE retention.erasure (
    id      uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    kind    text        NOT NULL,
    amount  int         NOT NULL CHECK (amount > 0),
    done_by uuid        NOT NULL REFERENCES access.account (id),
    done_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE retention.reminder (
    only_one boolean     PRIMARY KEY DEFAULT true CHECK (only_one),
    told_at  timestamptz NOT NULL
);

-- Two years, and ten when there is violence or a minor at risk. A measure in force keeps its report.
CREATE VIEW retention.due_report AS
SELECT r.id FROM safety.report r
WHERE r.status = 'CLOSED'
  AND (SELECT max(e.at) FROM safety.report_event e WHERE e.report_id = r.id AND e.kind = 'CLOSED')
      < now() - CASE WHEN r.category IN ('VIOLENCE', 'MINOR_AT_RISK') THEN interval '10 years' ELSE interval '2 years' END
  AND NOT EXISTS (SELECT 1 FROM safety.hidden_profile h WHERE h.report_id = r.id);

-- Five years without being part of the church, counted since the last time they became inactive.
CREATE VIEW retention.due_record AS
SELECT r.id FROM people.official_record r
WHERE r.membership = 'INACTIVE'
  AND (SELECT min(c.changed_at) FROM people.official_record_change c
       WHERE c.record_id = r.id
         AND c.version > COALESCE((SELECT max(o.version) FROM people.official_record_change o
                                   WHERE o.record_id = r.id AND o.membership <> 'INACTIVE'), 0))
      < now() - interval '5 years'
  AND (num_nonnulls(r.birth_date, r.email, r.address, r.neighborhood, r.occupation, r.campus) > 0
       OR EXISTS (SELECT 1 FROM people.official_record_change c WHERE c.record_id = r.id
                  AND num_nonnulls(c.birth_date, c.email, c.address, c.neighborhood, c.occupation, c.campus) > 0));

CREATE VIEW retention.due_data_request AS
SELECT id FROM people.data_request WHERE resolved_at < now() - interval '2 years';

CREATE VIEW retention.due_contact AS
SELECT id FROM talents.connection WHERE closed_at < now() - interval '1 year';

CREATE VIEW retention.due_invitation AS
SELECT id FROM access.invitation WHERE COALESCE(used_at, cancelled_at, expires_at) < now() - interval '90 days';

CREATE VIEW retention.due_visit AS
SELECT v.id FROM visits.visit v
WHERE v.status IN ('DONE', 'CANCELLED')
  AND (SELECT max(e.done_at) FROM visits.visit_event e WHERE e.visit_id = v.id AND e.kind IN ('DONE', 'CANCELLED'))
      < now() - interval '2 years';

-- Who did what: after five years. The last state of an account stays, because it is still in force.
CREATE TABLE retention.evidence (
    step  int  PRIMARY KEY,
    place text NOT NULL UNIQUE,
    since text NOT NULL,
    state boolean NOT NULL DEFAULT false
);
INSERT INTO retention.evidence (step, place, since, state) VALUES
    (1, 'access.role_assignment', 'ended_at', false),
    (2, 'access.status_change', 'changed_at', true),
    (3, 'access.verification_change', 'changed_at', true),
    (4, 'access.authenticator_removal', 'removed_at', false),
    (5, 'people.record_access', 'read_at', false),
    (6, 'people.record_export', 'exported_at', false),
    (7, 'prayer.prayer_event', 'done_at', false),
    (8, 'groups.group_event', 'done_at', false),
    (9, 'groups.home_offer_event', 'done_at', false),
    (10, 'volunteers.volunteer_event', 'done_at', false),
    (11, 'newcomers.welcome_event', 'done_at', false),
    (12, 'trips.trip_event', 'done_at', false),
    (13, 'care.care_event', 'done_at', false),
    (14, 'sharing.sharing_event', 'done_at', false),
    (15, 'learning.learning_event', 'done_at', false),
    (16, 'market.ad_event', 'done_at', false);

CREATE FUNCTION retention.old_evidence(each retention.evidence) RETURNS text LANGUAGE sql STABLE
SET search_path = pg_catalog AS $$
    SELECT format('FROM %s x WHERE x.%I < now() - interval ''5 years''', (each).place, (each).since)
        || CASE WHEN (each).state THEN format(' AND EXISTS (SELECT 1 FROM %s l WHERE l.account_id = x.account_id '
            || 'AND l.%2$I > x.%2$I)', (each).place, (each).since) ELSE '' END
$$;

CREATE FUNCTION retention.due(kind text) RETURNS int LANGUAGE plpgsql STABLE SECURITY DEFINER
SET search_path = pg_catalog AS $$
DECLARE
    part   retention.evidence;
    here   int;
    amount int := 0;
BEGIN
    CASE kind
        WHEN 'REPORTS' THEN SELECT count(*) INTO amount FROM retention.due_report;
        WHEN 'RECORDS' THEN SELECT count(*) INTO amount FROM retention.due_record;
        WHEN 'DATA_REQUESTS' THEN SELECT count(*) INTO amount FROM retention.due_data_request;
        WHEN 'CONTACTS' THEN SELECT count(*) INTO amount FROM retention.due_contact;
        WHEN 'INVITATIONS' THEN SELECT count(*) INTO amount FROM retention.due_invitation;
        WHEN 'VISITS' THEN SELECT count(*) INTO amount FROM retention.due_visit;
        WHEN 'EVIDENCE' THEN
            FOR part IN SELECT * FROM retention.evidence LOOP
                EXECUTE 'SELECT count(*) ' || retention.old_evidence(part) INTO here;
                amount := amount + here;
            END LOOP;
        ELSE RAISE EXCEPTION 'Unknown kind';
    END CASE;
    RETURN amount;
END;
$$;

-- Returns false, and erases nothing, when the quantity is not the one that the person accepted.
CREATE FUNCTION retention.erase(kind text, accepted int, person uuid) RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER
SET search_path = pg_catalog AS $$
DECLARE
    part retention.evidence;
    ids  uuid[];
BEGIN
    PERFORM pg_advisory_xact_lock(hashtext('retention'));
    IF accepted IS NULL OR accepted < 1 OR retention.due(kind) <> accepted THEN
        RETURN false;
    END IF;
    CASE kind
        WHEN 'REPORTS' THEN
            ids := ARRAY(SELECT id FROM retention.due_report);
            DELETE FROM safety.report_event WHERE report_id = ANY (ids);
            DELETE FROM safety.report_access WHERE report_id = ANY (ids);
            DELETE FROM safety.report WHERE id = ANY (ids);
        WHEN 'RECORDS' THEN
            -- The name and the dates of membership and baptism stay: they are the history of the church.
            ids := ARRAY(SELECT id FROM retention.due_record);
            UPDATE people.official_record SET birth_date = NULL, email = NULL, address = NULL, neighborhood = NULL,
                occupation = NULL, campus = NULL WHERE id = ANY (ids);
            UPDATE people.official_record_change SET birth_date = NULL, email = NULL, address = NULL,
                neighborhood = NULL, occupation = NULL, campus = NULL WHERE record_id = ANY (ids);
        WHEN 'DATA_REQUESTS' THEN
            DELETE FROM people.data_request WHERE id IN (SELECT id FROM retention.due_data_request);
        WHEN 'CONTACTS' THEN
            DELETE FROM talents.connection WHERE id IN (SELECT id FROM retention.due_contact);
        WHEN 'INVITATIONS' THEN
            ids := ARRAY(SELECT id FROM retention.due_invitation);
            -- That someone was verified, when and by whom stays.
            UPDATE access.verification_change SET invitation_id = NULL WHERE invitation_id = ANY (ids);
            DELETE FROM access.invitation WHERE id = ANY (ids);
        WHEN 'VISITS' THEN
            ids := ARRAY(SELECT id FROM retention.due_visit);
            DELETE FROM visits.visit_event WHERE visit_id = ANY (ids);
            DELETE FROM visits.visit WHERE id = ANY (ids);
        WHEN 'EVIDENCE' THEN
            DELETE FROM people.record_export_person WHERE export_id IN (SELECT id FROM people.record_export
                WHERE exported_at < now() - interval '5 years');
            FOR part IN SELECT * FROM retention.evidence ORDER BY step LOOP
                EXECUTE 'DELETE ' || retention.old_evidence(part);
            END LOOP;
        ELSE RAISE EXCEPTION 'Unknown kind';
    END CASE;
    INSERT INTO retention.erasure (kind, amount, done_by) VALUES (kind, accepted, person);
    RETURN true;
END;
$$;

REVOKE ALL ON ALL FUNCTIONS IN SCHEMA retention FROM PUBLIC;
