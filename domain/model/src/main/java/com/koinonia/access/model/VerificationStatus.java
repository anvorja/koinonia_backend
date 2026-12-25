package com.koinonia.access.model;

/** Identity verification. It is independent from membership and from the account status. */
public enum VerificationStatus {
    NOT_STARTED,
    PENDING,
    VERIFIED,
    REJECTED,
    REVOKED
}
