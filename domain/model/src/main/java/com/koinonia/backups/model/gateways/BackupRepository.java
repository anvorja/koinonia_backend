package com.koinonia.backups.model.gateways;

import com.koinonia.backups.model.BackupEvent;
import com.koinonia.backups.model.DeviceKey;
import com.koinonia.backups.model.Permission;
import com.koinonia.backups.model.Purpose;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BackupRepository {
    List<DeviceKey> findDevices(UUID accountId);

    /** @return false when that key is already here */
    boolean addDevice(DeviceKey device);

    /** @return false when another answer of the same key arrived first */
    boolean used(DeviceKey device, long uses, Instant at);

    boolean removeDevice(UUID accountId, UUID id);

    /** Only the last one of each purpose is valid. */
    void ask(UUID accountId, Purpose purpose, byte[] challenge, Instant until);

    /** It serves once, whatever the answer is. */
    Optional<byte[]> takeChallenge(UUID accountId, Purpose purpose, Instant now);

    void permit(UUID accountId, Permission permission);

    Optional<Permission> findPermit(UUID accountId, Instant now);

    /** It serves once: of two at the same time, only one gets it. */
    Optional<Permission> takePermit(UUID accountId, Instant now);

    /** It stays forever, also outside of this database. */
    void write(BackupEvent event);

    Optional<Instant> lastDelivery();

    List<BackupEvent> findLast(int most);
}
