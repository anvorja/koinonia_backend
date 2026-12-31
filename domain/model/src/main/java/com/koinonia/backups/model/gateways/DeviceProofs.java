package com.koinonia.backups.model.gateways;

import com.koinonia.backups.model.DeviceAnswer;
import com.koinonia.backups.model.DeviceKey;

/** Checks the answers of the devices. Every failure is {@code BackupException.notProved}. */
public interface DeviceProofs {
    /** The site the keys are tied to: they answer nobody else. */
    String site();

    /** @return the handle of the new key */
    byte[] checkNew(byte[] challenge, DeviceAnswer answer, DeviceKey.PublicKeyData key);

    /** @return the new count of uses */
    long check(byte[] challenge, DeviceAnswer answer, byte[] signature, DeviceKey device);
}
