package com.koinonia.backups.model;

/**
 * What a device answers to a challenge, as the browser gives it.
 *
 * @param clientData what the browser says: which challenge, and for which page
 * @param deviceData what the device says: for which page, and whether the person unlocked it
 */
public record DeviceAnswer(byte[] clientData, byte[] deviceData) {
}
