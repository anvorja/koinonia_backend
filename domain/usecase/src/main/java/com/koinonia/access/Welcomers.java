package com.koinonia.access;

import java.util.List;

/** Public API of the access module: who receives those who are new in the church. */
public interface Welcomers {
    /** The caller, only if they are of the team. Fails otherwise. */
    Welcomer welcomer(String subject);

    /** Everyone who is of the team today, to tell them that someone waits. */
    List<Identity> team();

    /** Those of them who may accompany someone. The super administrator watches over it and does not take part. */
    List<Identity> companions();

    /** @param coordinates sees who accompanies each one, and may choose it */
    record Welcomer(Identity person, boolean coordinates) {
    }
}
