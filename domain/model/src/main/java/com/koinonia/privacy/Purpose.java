package com.koinonia.privacy;

/**
 * Each use of personal data that someone decides on by themselves. Adding one never turns it on for anybody.
 */
public enum Purpose {
    /** Keep the data that the person writes. */
    PERSONAL_DATA(Audience.CHURCH_OFFICE, null),
    /** Call or write to the person. */
    CHURCH_CONTACT(Audience.CHURCH_OFFICE, PERSONAL_DATA),
    /** Show the name and the introduction. */
    COMMUNITY_PROFILE(Audience.COMMUNITY, PERSONAL_DATA),
    COMMUNITY_NEIGHBORHOOD(Audience.COMMUNITY, COMMUNITY_PROFILE),
    /** Show the membership and the baptism that the church confirmed. */
    COMMUNITY_MEMBERSHIP(Audience.COMMUNITY, COMMUNITY_PROFILE),
    /** Show the professions, trades, talents and interests, and let others ask for contact. */
    COMMUNITY_TALENTS(Audience.COMMUNITY, COMMUNITY_PROFILE),
    /** Appear near others, with a point on the map that is not the home. */
    COMMUNITY_NEARBY(Audience.COMMUNITY, COMMUNITY_PROFILE),
    /** Send what the person asks the assistant to the company that answers. It keeps nothing of theirs here. */
    ASSISTANT(Audience.CHURCH_OFFICE, null);

    private final Audience audience;
    private final Purpose parent;

    Purpose(Audience audience, Purpose parent) {
        this.audience = audience;
        this.parent = parent;
    }

    public Audience audience() {
        return audience;
    }

    /** Without that one, this one makes no sense; {@code null} when it depends on none. */
    public Purpose parent() {
        return parent;
    }

    public boolean dependsOn(Purpose other) {
        return parent != null && (parent == other || parent.dependsOn(other));
    }

    /** Nobody can decide on something that the policy they read does not explain. */
    public boolean isExplainedIn(String policy) {
        return this != ASSISTANT || policy.contains("\nAsistente\n");
    }

    public enum Audience {
        CHURCH_OFFICE,
        COMMUNITY
    }
}
