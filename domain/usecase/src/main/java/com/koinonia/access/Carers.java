package com.koinonia.access;

import java.util.List;

/**
 * Public API of the access module: who cares for people at home. The super administrator does not, unless they are also
 * a pastor or of the care team.
 */
public interface Carers {
    /** The caller, only if they do it. Fails otherwise. */
    Identity carer(String subject);

    /** Everyone who does it today. */
    List<Identity> team();
}
