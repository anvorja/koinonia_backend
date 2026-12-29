package com.koinonia.access;

import java.util.UUID;

/** Implemented by the modules that keep something of a person, to erase it with the account. */
public interface AccountDataHolder {
    /** Runs in the transaction that erases the account. */
    void eraseAccount(UUID accountId);
}
