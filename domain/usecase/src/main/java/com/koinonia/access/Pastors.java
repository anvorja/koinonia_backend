package com.koinonia.access;

import java.util.List;
import java.util.UUID;

/** Public API of the access module: who cares for the prayer requests. */
public interface Pastors {
    /** The caller, only if they review requests. Fails otherwise. */
    Pastor pastor(String subject);

    /** Everyone who reviews them today, to tell them that one arrived. */
    List<Pastor> all();

    /** @param readsPrivate also what is only for the pastors, which the super administrator never reads */
    record Pastor(UUID id, boolean readsPrivate) {
    }
}
