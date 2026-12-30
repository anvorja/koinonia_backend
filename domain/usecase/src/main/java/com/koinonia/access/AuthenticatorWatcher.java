package com.koinonia.access;

import java.util.UUID;

/** Something that must know when someone else took away the authenticator app of a person. */
public interface AuthenticatorWatcher {
    void authenticatorRemoved(UUID accountId);
}
