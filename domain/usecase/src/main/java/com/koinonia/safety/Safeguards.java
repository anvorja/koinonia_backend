package com.koinonia.safety;

import java.util.UUID;

/** Public API of the safety module. Whatever shows a person to another asks here first. */
public interface Safeguards {
    /** One of them blocked the other. It never says who. */
    boolean areApart(UUID one, UUID other);

    /** The church took the profile out of the community. */
    boolean isProfileHidden(UUID accountId);
}
