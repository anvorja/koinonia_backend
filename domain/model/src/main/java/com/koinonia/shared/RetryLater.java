package com.koinonia.shared;

/** Business error that goes away by waiting. */
public interface RetryLater {
    long retryAfterSeconds();

    /** Who did what, for the record of the server. It is never shown to people. */
    String auditText();
}
