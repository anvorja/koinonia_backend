package com.koinonia.emergency.model;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * People who go together to help someone. Nobody goes alone, and nobody reads the place before everyone said yes.
 *
 * @param accountId who asked for help
 */
public record Mission(UUID id, UUID emergencyId, UUID accountId, List<UUID> helpers, Set<UUID> accepted,
                      Status status, Instant createdAt, int version) {
    private static final int LEAST = 2;
    private static final int MOST = 6;

    public Mission {
        helpers = List.copyOf(helpers);
        accepted = Set.copyOf(accepted);
    }

    /** @param safe who sends them checked that the place is not in a closed zone */
    public static Mission send(UUID emergencyId, UUID accountId, List<UUID> helpers, boolean safe, Instant now) {
        final List<UUID> each = helpers == null ? List.of() : helpers.stream().distinct().toList();
        if (each.size() < LEAST || each.size() > MOST) {
            throw EmergencyException.invalid("Elige entre " + LEAST + " y " + MOST
                    + " personas. Nadie va solo.");
        }
        if (each.contains(accountId)) {
            throw EmergencyException.cannotGo();
        }
        if (!safe) {
            throw EmergencyException.invalid("Confirma que el lugar no está en una zona cerrada.");
        }
        return new Mission(UUID.randomUUID(), emergencyId, accountId, each, Set.of(), Status.OPEN, now, 1);
    }

    public boolean isOpen() {
        return status == Status.OPEN;
    }

    public boolean isGoing() {
        return isOpen() && accepted.containsAll(helpers);
    }

    public Mission accept(UUID helper) {
        requireOpenFor(helper);
        final Set<UUID> all = new HashSet<>(accepted);
        all.add(helper);
        return new Mission(id, emergencyId, accountId, helpers, all, status, createdAt, version + 1);
    }

    public Mission finish(UUID helper) {
        requireOpenFor(helper);
        if (!isGoing()) {
            throw EmergencyException.changed();
        }
        return end(Status.DONE);
    }

    public Mission cancel() {
        if (!isOpen()) {
            throw EmergencyException.changed();
        }
        return end(Status.CANCELLED);
    }

    private Mission end(Status last) {
        return new Mission(id, emergencyId, accountId, helpers, accepted, last, createdAt, version + 1);
    }

    private void requireOpenFor(UUID helper) {
        if (!isOpen() || !helpers.contains(helper)) {
            throw EmergencyException.notFound();
        }
    }

    public enum Status {
        OPEN,
        DONE,
        CANCELLED
    }
}
