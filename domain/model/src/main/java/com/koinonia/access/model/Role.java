package com.koinonia.access.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Responsibilities a person can receive. Visitor, congregant and member are not roles: they describe the relation of
 * the person with the church and never give authority over others.
 */
public enum Role {
    SUPER_ADMIN(null),
    PASTOR(null),
    SECRETARY(null),
    CARE_TEAM(null),
    WELCOME_TEAM(null),
    MINISTRY_LEADER(ScopeKind.MINISTRY),
    TERRITORIAL_COORDINATOR(ScopeKind.SECTOR),
    GROUP_LEADER(ScopeKind.GROUP),
    /** Changes who serves in the church, such as a new pastor, without reading the data of anyone. */
    CHURCH_ADMIN(null),
    TECHNICAL_ADMIN(null);

    private final ScopeKind scopeKind;

    Role(ScopeKind scopeKind) {
        this.scopeKind = scopeKind;
    }

    /** Kind of the scopes where it applies; {@code null} when it applies to the whole church. */
    public ScopeKind scopeKind() {
        return scopeKind;
    }

    /** Applies only to one group, ministry or sector, never to the whole church. */
    public boolean isScoped() {
        return scopeKind != null;
    }

    /**
     * Those who maintain the system may come from outside the church, so their roles need no verified member.
     */
    public boolean needsVerifiedPerson() {
        return this != TECHNICAL_ADMIN && this != SUPER_ADMIN;
    }

    /** Gives power over other people or reaches their data, so a stolen password must not be enough to use it. */
    public boolean needsSecondFactor() {
        return this == SUPER_ADMIN || this == PASTOR || this == SECRETARY || this == CARE_TEAM
                || this == WELCOME_TEAM || this == CHURCH_ADMIN || this == TECHNICAL_ADMIN;
    }

    /** May take away the access of a whole account, and give it back. */
    public boolean suspendsPeople() {
        return this == SUPER_ADMIN || this == PASTOR || this == CHURCH_ADMIN;
    }

    /** May close an account for ever. */
    public boolean closesAccounts() {
        return this == SUPER_ADMIN || this == CHURCH_ADMIN;
    }

    /** May read and attend what people report about others. */
    public boolean attendsReports() {
        return this == SUPER_ADMIN || this == PASTOR || this == CARE_TEAM;
    }

    /** May read what people ask to pray for before the community does. */
    public boolean reviewsPrayers() {
        return this == SUPER_ADMIN || this == PASTOR;
    }

    /** May decide that a group speaks for the church. */
    public boolean approvesGroups() {
        return this == SUPER_ADMIN || this == PASTOR;
    }

    /** May see where groups are missing in the whole city, and say which areas each sector has. */
    public boolean seesWholeCity() {
        return approvesGroups();
    }

    /** May see how many people wait for a group, only in the areas of their sector or in all. */
    public boolean seesCoverage() {
        return seesWholeCity() || this == TERRITORIAL_COORDINATOR;
    }

    /** May see how many people of the community live in each part of the city. Never who they are. */
    public boolean seesDistribution() {
        return this == SUPER_ADMIN || this == CHURCH_ADMIN;
    }

    /** May say what any ministry needs, and let someone do delicate tasks, such as caring for children. */
    public boolean clearsVolunteers() {
        return this == SUPER_ADMIN || this == PASTOR;
    }

    /** May ask for people to serve; who leads a ministry, only in that one. */
    public boolean organizesService() {
        return clearsVolunteers() || this == MINISTRY_LEADER;
    }

    /** May confirm who a person is, by inviting them or by verifying their account. */
    public boolean verifiesPeople() {
        return this == SUPER_ADMIN || this == PASTOR || this == SECRETARY;
    }

    /** May be sent to the home of someone who wants to be visited. A technical account goes nowhere. */
    public boolean visitsPeople() {
        return this != SUPER_ADMIN && (attendsReports() || verifiesPeople() || isScoped());
    }

    /** May publish and cancel what is in the agenda of the church. */
    public boolean editsAgenda() {
        return this == SUPER_ADMIN || this == PASTOR || this == SECRETARY;
    }

    /** May accompany who is new in the church, and read the phone they left for that. */
    public boolean welcomesPeople() {
        return coordinatesWelcome() || this == SECRETARY || this == WELCOME_TEAM;
    }

    /**
     * May arrange the visits to who needs help at home. The super administrator does not: those cases are only for who
     * cares for the person.
     */
    public boolean caresAtHome() {
        return this == PASTOR || this == CARE_TEAM;
    }

    /**
     * May read what people need and decide who receives what others give. The super administrator does not: asking for
     * help is only between the person and who attends them.
     */
    public boolean attendsNeeds() {
        return this == PASTOR || this == SECRETARY;
    }

    /** May say who accompanies each one. */
    public boolean coordinatesWelcome() {
        return this == SUPER_ADMIN || this == PASTOR;
    }

    /** May say when the office attends and what the church says about itself. */
    public boolean editsChurch() {
        return this == SUPER_ADMIN || this == CHURCH_ADMIN || this == SECRETARY;
    }

    /** May prepare the texts of the first steps. */
    public boolean writesWelcome() {
        return approvesWelcome() || this == SECRETARY || this == WELCOME_TEAM;
    }

    /** May publish those texts, because they say what the church believes. */
    public boolean approvesWelcome() {
        return this == SUPER_ADMIN || this == PASTOR;
    }

    /**
     * Roles that someone with this role may give or remove. The technical side and the pastoral side never mix, except
     * for the super administrator, who gives any role. Nobody gives that one: it comes from the server configuration.
     * Only that person names a church administrator, who could otherwise be replaced by a pastor of their choice.
     */
    public Set<Role> grants() {
        return switch (this) {
            case SUPER_ADMIN -> EnumSet.complementOf(EnumSet.of(SUPER_ADMIN));
            case PASTOR, CHURCH_ADMIN ->
                    EnumSet.complementOf(EnumSet.of(SUPER_ADMIN, CHURCH_ADMIN, TECHNICAL_ADMIN));
            case SECRETARY -> EnumSet.of(WELCOME_TEAM, MINISTRY_LEADER, TERRITORIAL_COORDINATOR, GROUP_LEADER);
            case TECHNICAL_ADMIN -> EnumSet.of(TECHNICAL_ADMIN);
            default -> EnumSet.noneOf(Role.class);
        };
    }
}
