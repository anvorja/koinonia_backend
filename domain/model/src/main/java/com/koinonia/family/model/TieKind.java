package com.koinonia.family.model;

/** What someone is to another person. It never gives access to anything. */
public enum TieKind {
    SPOUSE,
    PARENT,
    CHILD,
    ADOPTIVE_PARENT,
    ADOPTIVE_CHILD,
    STEP_PARENT,
    STEP_CHILD,
    SIBLING,
    HALF_SIBLING,
    STEP_SIBLING,
    GRANDPARENT,
    GRANDCHILD,
    GUARDIAN,
    WARD,
    CAREGIVER,
    CARED_FOR,
    OTHER;

    /** The same tie, seen by the other person. */
    public TieKind inverse() {
        return switch (this) {
            case PARENT -> CHILD;
            case CHILD -> PARENT;
            case ADOPTIVE_PARENT -> ADOPTIVE_CHILD;
            case ADOPTIVE_CHILD -> ADOPTIVE_PARENT;
            case STEP_PARENT -> STEP_CHILD;
            case STEP_CHILD -> STEP_PARENT;
            case GRANDPARENT -> GRANDCHILD;
            case GRANDCHILD -> GRANDPARENT;
            case GUARDIAN -> WARD;
            case WARD -> GUARDIAN;
            case CAREGIVER -> CARED_FOR;
            case CARED_FOR -> CAREGIVER;
            case SPOUSE, SIBLING, HALF_SIBLING, STEP_SIBLING, OTHER -> this;
        };
    }
}
