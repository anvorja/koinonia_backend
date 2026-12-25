package com.koinonia.access.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Responsibilities a person can receive. Visitor, congregant and member are not roles: they describe the relation of
 * the person with the church and never give authority over others.
 */
public enum Role {
    SUPER_ADMIN(false),
    PASTOR(false),
    SECRETARY(false),
    CARE_TEAM(false),
    WELCOME_TEAM(false),
    MINISTRY_LEADER(true),
    TERRITORIAL_COORDINATOR(true),
    GROUP_LEADER(true),
    TECHNICAL_ADMIN(false);

    private final boolean scoped;

    Role(boolean scoped) {
        this.scoped = scoped;
    }

    /** Applies only to one group, ministry or territory, never to the whole church. */
    public boolean isScoped() {
        return scoped;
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
                || this == TECHNICAL_ADMIN;
    }

    /** May take away the access of a whole account, and give it back. */
    public boolean suspendsPeople() {
        return this == SUPER_ADMIN || this == PASTOR;
    }

    /** May confirm who a person is, by inviting them or by verifying their account. */
    public boolean verifiesPeople() {
        return this == SUPER_ADMIN || this == PASTOR || this == SECRETARY;
    }

    /**
     * Roles that someone with this role may give or remove. The technical side and the pastoral side never mix, except
     * for the super administrator, who gives any role. Nobody gives that one: it comes from the server configuration.
     */
    public Set<Role> grants() {
        return switch (this) {
            case SUPER_ADMIN -> EnumSet.complementOf(EnumSet.of(SUPER_ADMIN));
            case PASTOR -> EnumSet.complementOf(EnumSet.of(SUPER_ADMIN, TECHNICAL_ADMIN));
            case SECRETARY -> EnumSet.of(WELCOME_TEAM, MINISTRY_LEADER, TERRITORIAL_COORDINATOR, GROUP_LEADER);
            case TECHNICAL_ADMIN -> EnumSet.of(TECHNICAL_ADMIN);
            default -> EnumSet.noneOf(Role.class);
        };
    }
}
