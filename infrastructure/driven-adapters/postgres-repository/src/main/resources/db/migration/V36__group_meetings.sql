-- Why the church stopped one for a while. Meanwhile nobody finds it nor sees where it meets.
ALTER TABLE groups.church_group ADD COLUMN paused_why text;
ALTER TABLE groups.church_group ADD CONSTRAINT church_group_paused_check
    CHECK (paused_why IS NULL OR status = 'OFFICIAL');

ALTER TABLE groups.group_event DROP CONSTRAINT group_event_kind_check;
ALTER TABLE groups.group_event ADD CONSTRAINT group_event_kind_check
    CHECK (kind IN ('APPROVED', 'RETURNED', 'REJECTED', 'HOST_AGREED', 'HOST_LEFT', 'MEMBER_ACCEPTED',
                    'MEMBER_DECLINED', 'MEMBER_REMOVED', 'PAUSED', 'RESUMED', 'LEADER_CHANGED'));

-- Only what the leader changed or added: the weekly ones come from the day of the group.
CREATE TABLE groups.meeting (
    group_id  uuid    NOT NULL REFERENCES groups.church_group (id) ON DELETE CASCADE,
    day       date    NOT NULL,
    starts_at time,
    topic     text,
    extra     boolean NOT NULL,
    cancelled boolean NOT NULL,
    PRIMARY KEY (group_id, day)
);

-- Whoever leaves the group takes their answers with them, whatever fails in the application.
CREATE TABLE groups.attendance (
    group_id   uuid    NOT NULL,
    account_id uuid    NOT NULL,
    day        date    NOT NULL,
    going      boolean NOT NULL,
    PRIMARY KEY (group_id, account_id, day),
    FOREIGN KEY (group_id, account_id) REFERENCES groups.membership (group_id, account_id) ON DELETE CASCADE
);
CREATE INDEX attendance_day_idx ON groups.attendance (day);

ALTER TABLE prayer.prayer ADD COLUMN group_id uuid;
ALTER TABLE prayer.prayer DROP CONSTRAINT prayer_audience_check;
ALTER TABLE prayer.prayer ADD CONSTRAINT prayer_audience_check
    CHECK (audience IN ('ONLY_ME', 'PASTORS', 'GROUP', 'COMMUNITY'));
ALTER TABLE prayer.prayer DROP CONSTRAINT prayer_check;
ALTER TABLE prayer.prayer ADD CONSTRAINT prayer_published_check
    CHECK (status <> 'PUBLISHED' OR (audience IN ('GROUP', 'COMMUNITY') AND until IS NOT NULL));
ALTER TABLE prayer.prayer ADD CONSTRAINT prayer_group_check CHECK ((audience = 'GROUP') = (group_id IS NOT NULL));
CREATE INDEX prayer_group_idx ON prayer.prayer (group_id) WHERE group_id IS NOT NULL;
