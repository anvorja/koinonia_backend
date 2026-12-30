package com.koinonia.access.model;

import java.time.Instant;
import java.util.UUID;

/** Evidence of who took away the authenticator app of someone who lost their phone. */
public record AuthenticatorRemoval(UUID accountId, UUID removedBy, Instant removedAt) {
    /** @param code of the person, written by who removes it after seeing who they are */
    public static AuthenticatorRemoval of(Account account, String code, UUID removedBy, Instant when) {
        if (code == null || !account.code().equalsIgnoreCase(code.strip())) {
            throw RoleChangeException.wrongCode();
        }
        return new AuthenticatorRemoval(account.id(), removedBy, when);
    }
}
