package com.koinonia.backups.model.gateways;

import com.koinonia.backups.model.BackupEvent;
import com.koinonia.backups.model.CopyRequest;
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

    /** It serves once, and only in its window: of two at the same time, only one gets it. */
    Optional<Permission> takePermit(UUID accountId, String window, Instant now);

    void forbid(UUID accountId);

    /** One for each account: the last one. */
    void ask(CopyRequest request);

    Optional<CopyRequest> findRequest(UUID accountId, Instant now);

    void wrongNumber(UUID id);

    /** @return false when someone else took it first */
    boolean endRequest(UUID id);

    /** Whether some device was ever added, although it is not here any more. */
    boolean hadDevices(UUID accountId);

    int countRefused(UUID accountId, Instant since);

    /** It stays forever. */
    void write(BackupEvent event);

    Optional<Instant> lastDelivery();

    List<BackupEvent> findLast(int most);
}
