package com.koinonia.access.model.gateways;

import com.koinonia.access.model.AuthenticatorRemoval;

/** Written once and never changed. */
@FunctionalInterface
public interface AuthenticatorRemovals {
    void save(AuthenticatorRemoval removal);
}
