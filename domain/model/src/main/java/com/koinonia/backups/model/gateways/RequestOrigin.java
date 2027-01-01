package com.koinonia.backups.model.gateways;

import com.koinonia.backups.model.Origin;
import java.util.Optional;

/** From where the current request comes. */
public interface RequestOrigin {
    Origin current();

    /**
     * Mark of the session of the browser, which does not serve to get into it. Empty for the app: a copy is only
     * downloaded in the web.
     */
    Optional<String> window();
}
