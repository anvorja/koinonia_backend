package com.koinonia.access;

import java.util.List;
import java.util.UUID;

/** Public API of the access module: who watches over the community without taking part in it. */
public interface Supervision {
    /** Fails unless the caller runs the platform, and proved it with a second factor. */
    void check(String subject);

    boolean isSupervisor(String subject);

    /** Their accounts. */
    List<UUID> supervisors();

    /** The administrators of the church, who know who watches. */
    List<UUID> churchAdmins();
}
