package com.koinonia.backups.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.backups.model.BackupEvent;
import com.koinonia.backups.model.BackupException;
import com.koinonia.backups.model.DeviceAnswer;
import com.koinonia.backups.model.DeviceKey;
import com.koinonia.backups.model.MadeCopy;
import com.koinonia.backups.model.Permission;
import com.koinonia.backups.model.Purpose;
import com.koinonia.backups.model.gateways.AuditTrail;
import com.koinonia.backups.model.gateways.BackupRepository;
import com.koinonia.backups.model.gateways.CodeProof;
import com.koinonia.backups.model.gateways.CopyMaker;
import com.koinonia.backups.model.gateways.DeviceProofs;
import com.koinonia.backups.model.gateways.RequestOrigin;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Who runs the platform downloads a copy of all the data. It holds what they may not read in the pages, so it asks for
 * a recent code of their authenticator app and for the lock of a device they added, it leaves encrypted with a key that
 * this server cannot use to open it, and the administrators of the church are told each time. Nothing is restored here.
 */
public class KeepBackupsUseCase {
    private static final Duration WINDOW = Duration.ofMinutes(10);
    private static final Duration ANSWER = Duration.ofMinutes(5);
    private static final Duration EVERY = Duration.ofHours(24);
    private static final int CHALLENGE_BYTES = 32;
    private static final int MAX_DEVICES = 5;
    private static final int SHOWN = 1000;

    private final Supervision supervision;
    private final People people;
    private final CodeProof code;
    private final RequestOrigin origin;
    private final BackupRepository backups;
    private final AuditTrail trail;
    private final DeviceProofs proofs;
    private final CopyMaker maker;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public KeepBackupsUseCase(Supervision supervision, People people, CodeProof code, RequestOrigin origin,
                              BackupRepository backups, AuditTrail trail, DeviceProofs proofs, CopyMaker maker,
                              Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.supervision = supervision;
        this.people = people;
        this.code = code;
        this.origin = origin;
        this.backups = backups;
        this.trail = trail;
        this.proofs = proofs;
        this.maker = maker;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public State read(String subject) {
        final UUID caller = caller(subject);
        final Instant now = clock.instant();
        return new State(maker.isReady(), codeUntil(now).orElse(null), backups.findDevices(caller),
                backups.findPermit(caller, now).map(Permission::until).orElse(null), nextAt(now).orElse(null));
    }

    /** Everything that was done with the copies, the last thing first. */
    public History history(String subject) {
        supervision.check(subject);
        final List<BackupEvent> events = backups.findLast(SHOWN);
        return new History(events, people.findAll(events.stream().map(BackupEvent::madeBy).distinct().toList())
                .stream().collect(Collectors.toMap(Identity::id, Function.identity())));
    }

    /** Before adding a device. The answer goes to {@link #addDevice}. */
    public Question askDevice(String subject) {
        final UUID caller = withCode(subject);
        if (backups.findDevices(caller).size() >= MAX_DEVICES) {
            throw BackupException.tooManyDevices();
        }
        return ask(caller, Purpose.ADD_DEVICE);
    }

    /** @param signed that they signed the commitment of confidentiality before the board of the church */
    public void addDevice(String subject, String name, boolean signed, DeviceAnswer answer,
                          DeviceKey.PublicKeyData key) {
        final UUID caller = withCode(subject);
        final String clean = DeviceKey.name(name);
        if (!signed) {
            throw BackupException.invalidDevice();
        }
        final byte[] handle = proofs.checkNew(take(caller, Purpose.ADD_DEVICE), answer, key);
        trail.keep(unitOfWork.run(() -> {
            if (!backups.addDevice(new DeviceKey(UUID.randomUUID(), caller, clean, handle, key, 0, clock.instant(),
                    null))) {
                throw BackupException.notProved();
            }
            tell(NoticeKind.BACKUP_DEVICE_ADDED);
            return write(BackupEvent.Kind.DEVICE_ADDED, caller, clean);
        }));
    }

    public void removeDevice(String subject, UUID id) {
        final UUID caller = caller(subject);
        final DeviceKey device = backups.findDevices(caller).stream().filter(each -> each.id().equals(id)).findFirst()
                .orElseThrow(BackupException::notFound);
        trail.keep(unitOfWork.run(() -> {
            if (!backups.removeDevice(caller, id)) {
                throw BackupException.notFound();
            }
            return write(BackupEvent.Kind.DEVICE_REMOVED, caller, device.name());
        }));
        // What that device permitted goes with it.
        backups.takePermit(caller, clock.instant());
    }

    public Question askPermit(String subject) {
        return ask(withCode(subject), Purpose.PERMIT);
    }

    /** @param handle of the key that answers */
    public void permit(String subject, byte[] handle, DeviceAnswer answer, byte[] signature) {
        final UUID caller = withCode(subject);
        try {
            final DeviceKey device = answered(caller, handle, answer, signature);
            trail.keep(unitOfWork.run(() -> {
                backups.permit(caller, new Permission(clock.instant().plus(WINDOW), device.name()));
                return write(BackupEvent.Kind.PERMITTED, caller, device.name());
            }));
        } catch (BackupException refused) {
            trail.keep(write(BackupEvent.Kind.REFUSED, caller, null));
            throw refused;
        }
    }

    private DeviceKey answered(UUID caller, byte[] handle, DeviceAnswer answer, byte[] signature) {
        final byte[] challenge = take(caller, Purpose.PERMIT);
        final DeviceKey device = backups.findDevices(caller).stream()
                .filter(each -> Arrays.equals(each.handle(), handle)).findFirst()
                .orElseThrow(BackupException::notProved);
        final long uses = proofs.check(challenge, answer, signature, device);
        if (!backups.used(device, uses, clock.instant())) {
            throw BackupException.notProved();
        }
        return device;
    }

    public void forbid(String subject) {
        backups.takePermit(caller(subject), clock.instant());
    }

    /**
     * The caller closes the copy when it is delivered.
     *
     * @param name with which they will keep it
     */
    public Ready make(String subject, String name) {
        final UUID caller = caller(subject);
        final Instant now = clock.instant();
        if (nextAt(now).isPresent()) {
            throw BackupException.tooSoon();
        }
        final Permission permission = backups.takePermit(caller, now).orElseThrow(BackupException::notPermitted);
        MadeCopy made = null;
        try {
            made = maker.make();
            final BackupEvent copy = new BackupEvent(UUID.randomUUID(), UUID.randomUUID(), BackupEvent.Kind.COPY_MADE,
                    caller, now, origin.current(), permission.device(),
                    new BackupEvent.CopyFile(name, made.size(), made.digest()));
            unitOfWork.run(() -> {
                backups.write(copy);
                tell(NoticeKind.BACKUP_MADE);
                return copy;
            });
            trail.keep(copy);
            return new Ready(copy, made);
        } catch (RuntimeException failed) {
            if (made != null) {
                made.close();
            }
            // Nothing left the server, so they may try again without unlocking their device.
            backups.permit(caller, permission);
            throw failed;
        }
    }

    /** The whole file was sent. */
    public void delivered(BackupEvent copy) {
        final BackupEvent delivery = new BackupEvent(UUID.randomUUID(), copy.copyId(), BackupEvent.Kind.COPY_DELIVERED,
                copy.madeBy(), clock.instant(), copy.origin(), copy.device(), copy.file());
        backups.write(delivery);
        trail.keep(delivery);
    }

    private BackupEvent write(BackupEvent.Kind kind, UUID caller, String device) {
        final BackupEvent event = new BackupEvent(UUID.randomUUID(), null, kind, caller, clock.instant(),
                origin.current(), device, null);
        backups.write(event);
        return event;
    }

    private UUID caller(String subject) {
        supervision.check(subject);
        return people.caller(subject).id();
    }

    private UUID withCode(String subject) {
        final UUID caller = caller(subject);
        if (codeUntil(clock.instant()).isEmpty()) {
            throw BackupException.codeNeeded();
        }
        return caller;
    }

    private Optional<Instant> codeUntil(Instant now) {
        return code.writtenAt().map(at -> at.plus(WINDOW)).filter(now::isBefore);
    }

    private Optional<Instant> nextAt(Instant now) {
        return backups.lastDelivery().map(at -> at.plus(EVERY)).filter(now::isBefore);
    }

    private Question ask(UUID caller, Purpose purpose) {
        final byte[] challenge = new byte[CHALLENGE_BYTES];
        random.nextBytes(challenge);
        backups.ask(caller, purpose, challenge, clock.instant().plus(ANSWER));
        return new Question(challenge, proofs.site(), caller, backups.findDevices(caller).stream()
                .map(DeviceKey::handle).toList());
    }

    private byte[] take(UUID caller, Purpose purpose) {
        return backups.takeChallenge(caller, purpose, clock.instant()).orElseThrow(BackupException::notProved);
    }

    /** Also themselves: if it was not them, this is how they know. */
    private void tell(NoticeKind kind) {
        notices.send(kind, Stream.concat(supervision.supervisors().stream(), supervision.churchAdmins().stream())
                .distinct().toList());
    }

    /**
     * @param codeUntil   until when the last code serves; {@code null} when another one is needed
     * @param permitUntil until when the copy is permitted; {@code null} when it is not
     * @param nextAt      from when another copy may be made; {@code null} when now
     */
    public record State(boolean ready, Instant codeUntil, List<DeviceKey> devices, Instant permitUntil,
                        Instant nextAt) {
    }

    /** @param people who did each thing */
    public record History(List<BackupEvent> events, Map<UUID, Identity> people) {
        public boolean delivered(BackupEvent copy) {
            return events.stream().anyMatch(each -> each.kind() == BackupEvent.Kind.COPY_DELIVERED
                    && each.copyId().equals(copy.copyId()));
        }
    }

    /** @param handles of the devices already added */
    public record Question(byte[] challenge, String site, UUID accountId, List<byte[]> handles) {
    }

    public record Ready(BackupEvent copy, MadeCopy file) {
    }
}
