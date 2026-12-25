package com.koinonia.access.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Responsibilities a person can receive. Visitor, congregant and member are not roles: they describe the relation of
 * the person with the church and never give authority over others.
 */
public enum Role {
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
     * The technical administrator maintains the system and may be someone from outside the church, so that role needs
     * no verified member and gives no access to the community.
     */
    public boolean needsVerifiedPerson() {
        return this != TECHNICAL_ADMIN;
    }

    /** Roles that someone with this role may give or remove. The technical side and the pastoral side never mix. */
    public Set<Role> grants() {
        return switch (this) {
            case PASTOR -> EnumSet.complementOf(EnumSet.of(TECHNICAL_ADMIN));
            case SECRETARY -> EnumSet.of(WELCOME_TEAM, MINISTRY_LEADER, TERRITORIAL_COORDINATOR, GROUP_LEADER);
            case TECHNICAL_ADMIN -> EnumSet.of(TECHNICAL_ADMIN);
            default -> EnumSet.noneOf(Role.class);
        };
    }
}
