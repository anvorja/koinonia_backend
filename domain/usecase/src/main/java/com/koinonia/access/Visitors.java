package com.koinonia.access;

import java.util.UUID;

/** Public API of the access module: who may be sent to the home of someone. */
public interface Visitors {
    /** Has today a role that takes care of others: without it, they stop seeing the visits they had. */
    boolean mayVisit(UUID accountId);
}
