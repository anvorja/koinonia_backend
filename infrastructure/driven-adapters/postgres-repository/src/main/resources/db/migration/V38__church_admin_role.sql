-- Whoever the church names to change who serves: a new pastor, a secretary or a leader.
ALTER TABLE access.role_assignment DROP CONSTRAINT role_assignment_role_check;
ALTER TABLE access.role_assignment ADD CONSTRAINT role_assignment_role_check
    CHECK (role IN ('PASTOR', 'SECRETARY', 'CARE_TEAM', 'WELCOME_TEAM', 'MINISTRY_LEADER',
        'TERRITORIAL_COORDINATOR', 'GROUP_LEADER', 'CHURCH_ADMIN', 'TECHNICAL_ADMIN'));
