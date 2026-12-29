package com.koinonia.access;

/** Public API of the access module: who watches over the community without taking part in it. */
public interface Supervision {
    /** Fails unless the caller runs the platform, and proved it with a second factor. */
    void check(String subject);

    boolean isSupervisor(String subject);
}
