package com.koinonia.backups.model.gateways;

import com.koinonia.backups.model.MadeCopy;

public interface CopyMaker {
    /** Whether this server can make copies, and has the key to encrypt them. */
    boolean isReady();

    /** Fails with {@code BackupException.unavailable} instead of giving an incomplete copy. */
    MadeCopy make();
}
