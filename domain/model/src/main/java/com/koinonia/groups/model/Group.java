package com.koinonia.groups.model;

import com.koinonia.groups.Rhythm;
import com.koinonia.shared.WhatsAppGroup;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

/**
 * People that meet in a home. Once official it shares its id with the scope that its leaders have in charge.
 *
 * @param proposedBy {@code null} when that person asked the church to forget them
 * @param hostId     who offers the home; {@code null} while there is nobody
 * @param hostAgreed that person said yes, and wrote the place
 * @param place      address of the home, only for those who meet there; {@code null} until the host agrees
 * @param note       why it was returned or rejected, for who proposed it
 * @param chat       WhatsApp group, only for those who are in; {@code null} when there is none
 * @param pausedWhy  why the church stopped it for a while, for its leader; {@code null} when it goes on
 */
public record Group(UUID id, UUID proposedBy, Details details, UUID hostId, boolean hostAgreed, String place,
                    GroupStatus status, String note, String pausedWhy, String chat, Instant createdAt,
                    Instant changedAt,
                    int version) {
    public static final int MAX_PROPOSALS = 3;
    private static final int NAME_MIN = 2;
    private static final int NAME_MAX = 80;
    private static final int ABOUT_MIN = 10;
    private static final int ABOUT_MAX = 500;
    private static final int ZONE_MAX = 80;
    private static final int PLACE_MIN = 5;
    private static final int PLACE_MAX = 200;
    private static final int NOTE_MIN = 5;
    private static final int NOTE_MAX = 300;
    private static final int CAPACITY_MIN = 2;
    private static final int CAPACITY_MAX = 50;

    /** The person who proposes it offers their own home. */
    public static Group atHome(UUID proposedBy, Details details, String place, Instant now) {
        return new Group(UUID.randomUUID(), proposedBy, details.checked(), proposedBy, true, cleanPlace(place),
                GroupStatus.PROPOSED, null, null, null, now, now, 1);
    }

    /** Someone else has to agree before anybody approves it. */
    public static Group hostedBy(UUID host, UUID proposedBy, Details details, Instant now) {
        return new Group(UUID.randomUUID(), proposedBy, details.checked(), host, false, null, GroupStatus.PROPOSED,
                null, null, null, now, now, 1);
    }

    /** The pastor reads again whatever changes before the approval. The name of an official one is not changed here. */
    public Group edit(Details given, Instant now) {
        final Details clean = given.checked();
        if (status == GroupStatus.OFFICIAL) {
            return with(new Details(details.name(), clean.about(), clean.zone(), clean.day(), clean.time(),
                    clean.capacity(), given.rhythm() == null ? details.rhythm() : clean.rhythm()), status, note, now);
        }
        requireOpen();
        return with(given.rhythm() == null ? clean.every(details.rhythm()) : clean, GroupStatus.PROPOSED, null, now);
    }

    /**
     * To another home. The pastor reads it again if it was not official yet.
     *
     * @param address only when the person who asks for it offers their own; {@code null} when the host has to agree
     */
    public Group moveTo(UUID host, String address, Instant now) {
        requireOpen();
        return new Group(id, proposedBy, details, host, address != null, address == null ? null : cleanPlace(address),
                isOfficial() ? status : GroupStatus.PROPOSED, null, pausedWhy, chat, createdAt, now, version + 1);
    }

    /** The host agrees, or corrects the address. */
    public Group open(String address, Instant now) {
        requireOpen();
        return new Group(id, proposedBy, details, hostId, true, cleanPlace(address), status, note, pausedWhy, chat,
                createdAt, now, version + 1);
    }

    /** The host said no or changed their mind: the address is forgotten at once. */
    public Group withoutHost(Instant now) {
        return new Group(id, proposedBy, details, null, false, null, status, note, pausedWhy, chat, createdAt, now,
                version + 1);
    }

    public Group withoutProposer(Instant now) {
        return new Group(id, null, details, hostId, hostAgreed, place, status, note, pausedWhy, chat, createdAt, now,
                version + 1);
    }

    public Group approve(Instant now) {
        requireProposed();
        if (!hostAgreed) {
            throw GroupException.noHost();
        }
        return with(details, GroupStatus.OFFICIAL, null, now);
    }

    public Group giveBack(String why, Instant now) {
        requireProposed();
        return with(details, GroupStatus.RETURNED, cleanNote(why), now);
    }

    public Group reject(String why, Instant now) {
        requireProposed();
        return with(details, GroupStatus.REJECTED, cleanNote(why), now);
    }

    /** Nobody finds it nor sees where it meets until it goes on. */
    public Group pause(String why, Instant now) {
        if (!isOfficial() || isPaused()) {
            throw GroupException.changed();
        }
        return paused(cleanNote(why), now);
    }

    public Group resume(Instant now) {
        if (!isPaused()) {
            throw GroupException.changed();
        }
        return paused(null, now);
    }

    /** @param link {@code null} to take it away */
    public Group chatAt(String link, Instant now) {
        if (!isOfficial()) {
            throw GroupException.changed();
        }
        final String clean = WhatsAppGroup.isNone(link) ? null : WhatsAppGroup.clean(link)
                .orElseThrow(() -> GroupException.invalid(WhatsAppGroup.HELP));
        return new Group(id, proposedBy, details, hostId, hostAgreed, place, status, note, pausedWhy, clean, createdAt,
                now, version + 1);
    }

    public boolean sameSchedule(Group other) {
        return details.day() == other.details.day() && details.time().equals(other.details.time())
                && details.rhythm() == other.details.rhythm();
    }

    public boolean isPaused() {
        return pausedWhy != null;
    }

    public boolean isOfficial() {
        return status == GroupStatus.OFFICIAL;
    }

    public boolean isHostedBy(UUID accountId) {
        return accountId.equals(hostId);
    }

    /** One that was rejected stays as it was. */
    private void requireOpen() {
        if (status == GroupStatus.REJECTED) {
            throw GroupException.changed();
        }
    }

    private void requireProposed() {
        if (status != GroupStatus.PROPOSED) {
            throw GroupException.changed();
        }
    }

    private Group with(Details next, GroupStatus after, String why, Instant now) {
        return new Group(id, proposedBy, next, hostId, hostAgreed, place, after, why, pausedWhy, chat, createdAt, now,
                version + 1);
    }

    private Group paused(String why, Instant now) {
        return new Group(id, proposedBy, details, hostId, hostAgreed, place, status, note, why, chat, createdAt, now,
                version + 1);
    }

    private static String cleanPlace(String given) {
        return clean(given, PLACE_MIN, PLACE_MAX, "Dirección");
    }

    private static String cleanNote(String given) {
        return clean(given, NOTE_MIN, NOTE_MAX, "Motivo");
    }

    private static String clean(String given, int min, int max, String name) {
        final String clean = given == null ? "" : given.strip();
        if (clean.length() < min || clean.length() > max) {
            throw GroupException.invalid(name + ": escribe entre " + min + " y " + max + " caracteres.");
        }
        return clean;
    }

    /** The address never reaches a log. */
    @Override
    public String toString() {
        return "Group[" + id + ", " + status + "]";
    }

    /**
     * What the community may read. It never has the address.
     *
     * @param zone     neighborhood, or part of the city
     * @param capacity how many may join, without counting who leads and who hosts
     * @param rhythm   how often they meet; {@code null} only in what someone writes, to leave it as it was
     */
    public record Details(String name, String about, String zone, DayOfWeek day, LocalTime time, int capacity,
                          Rhythm rhythm) {
        /** Every week, or as it was. */
        public Details(String name, String about, String zone, DayOfWeek day, LocalTime time, int capacity) {
            this(name, about, zone, day, time, capacity, null);
        }

        private Details every(Rhythm other) {
            return new Details(name, about, zone, day, time, capacity, other);
        }

        Details checked() {
            if (day == null || time == null) {
                throw GroupException.invalid("Elige el día y la hora en que se reúnen.");
            }
            if (capacity < CAPACITY_MIN || capacity > CAPACITY_MAX) {
                throw GroupException.invalid("Cupos: escribe un número entre " + CAPACITY_MIN + " y " + CAPACITY_MAX
                        + ".");
            }
            return new Details(clean(name, NAME_MIN, NAME_MAX, "Nombre").replaceAll("\\s+", " "),
                    clean(about, ABOUT_MIN, ABOUT_MAX, "De qué se trata"),
                    clean(zone, NAME_MIN, ZONE_MAX, "Barrio").replaceAll("\\s+", " "), day, time, capacity,
                    rhythm == null ? Rhythm.EVERY_WEEK : rhythm);
        }
    }
}
