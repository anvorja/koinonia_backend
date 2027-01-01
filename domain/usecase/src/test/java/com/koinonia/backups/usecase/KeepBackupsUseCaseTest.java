package com.koinonia.backups.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.backups.model.BackupEvent;
import com.koinonia.backups.model.BackupEvent.Kind;
import com.koinonia.backups.model.BackupException;
import com.koinonia.backups.model.CopyRequest;
import com.koinonia.backups.model.DeviceAnswer;
import com.koinonia.backups.model.DeviceKey;
import com.koinonia.backups.model.MadeCopy;
import com.koinonia.backups.model.Origin;
import com.koinonia.backups.model.Permission;
import com.koinonia.backups.model.Purpose;
import com.koinonia.backups.model.gateways.BackupRepository;
import com.koinonia.backups.model.gateways.CopyMaker;
import com.koinonia.backups.model.gateways.DeviceProofs;
import com.koinonia.backups.model.gateways.RequestOrigin;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class KeepBackupsUseCaseTest {
    private static final String BOSS = "boss";
    private static final UUID WHO = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();
    private static final byte[] HANDLE = {7};
    private static final byte[] SIGNATURE = {1};
    private static final DeviceAnswer ANSWER = new DeviceAnswer(new byte[0], new byte[0]);
    private static final DeviceKey.PublicKeyData KEY = new DeviceKey.PublicKeyData(new byte[] {9}, -7);

    private final Supervision supervision = Mockito.mock(Supervision.class);
    private final People people = Mockito.mock(People.class);
    private final DeviceProofs proofs = Mockito.mock(DeviceProofs.class);
    private final CopyMaker maker = Mockito.mock(CopyMaker.class);
    private final MadeCopy file = Mockito.mock(MadeCopy.class);
    private final Clock clock = Mockito.mock(Clock.class);
    private final Stored stored = new Stored();
    private final List<BackupEvent> outside = new ArrayList<>();
    private final List<String> told = new ArrayList<>();
    private Instant now = Instant.parse("2027-01-04T12:00:00Z");
    private Instant code = now;
    private String window = "mine";
    private final KeepBackupsUseCase keep = new KeepBackupsUseCase(supervision, people,
            () -> Optional.ofNullable(code),
            new RequestOrigin() {
                @Override
                public Origin current() {
                    return new Origin("10.0.0.1", "Firefox/146.0");
                }

                @Override
                public Optional<String> window() {
                    return Optional.ofNullable(window);
                }
            }, stored, outside::add, proofs, maker,
            (kind, who) -> who.forEach(each -> told.add(kind + (each.equals(WHO) ? " boss" : " admin"))),
            new UnitOfWork() {
                @Override
                public <T> T run(Supplier<T> work) {
                    return work.get();
                }
            }, clock);

    @BeforeEach
    void someone() {
        Mockito.when(clock.instant()).thenAnswer(asked -> now);
        Mockito.when(people.caller(BOSS)).thenReturn(new Identity(WHO, "Kandres", "0000AAAA"));
        Mockito.when(people.findAll(Mockito.any())).thenReturn(List.of(new Identity(WHO, "Kandres", "0000AAAA")));
        Mockito.when(supervision.supervisors()).thenReturn(List.of(WHO));
        Mockito.when(supervision.churchAdmins()).thenReturn(List.of(ADMIN, WHO));
        Mockito.doThrow(BackupException.notPermitted()).when(supervision).check("pastor");
        Mockito.when(proofs.site()).thenReturn("app.test");
        Mockito.when(proofs.checkNew(Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(HANDLE);
        Mockito.when(proofs.check(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(3L);
        Mockito.when(maker.isReady()).thenReturn(true);
        Mockito.when(maker.make()).thenReturn(file);
        Mockito.when(file.size()).thenReturn(10L);
        Mockito.when(file.digest()).thenReturn("abc");
    }

    @Test
    void everyStepIsNeededInItsOrder() {
        fails("COPY_NOT_PERMITTED", () -> keep.make(BOSS, "copia.p7m"));
        fails("DEVICE_NOT_PROVED", () -> keep.permit(BOSS, HANDLE, ANSWER, SIGNATURE));
        assertThat(keep.askPermit(BOSS).handles()).isEmpty();
        fails("DEVICE_NOT_PROVED", () -> keep.permit(BOSS, HANDLE, ANSWER, SIGNATURE));
        addDevice();
        assertThat(told).containsExactly("BACKUP_DEVICE_ADDED boss", "BACKUP_DEVICE_ADDED admin");
        final KeepBackupsUseCase.Question question = keep.askPermit(BOSS);
        assertThat(question.handles()).containsExactly(HANDLE);
        assertThat(question.challenge()).hasSize(32);
        assertThat(question.site()).isEqualTo("app.test");
        keep.permit(BOSS, HANDLE, ANSWER, SIGNATURE);
        assertThat(keep.read(BOSS).permitUntil()).isEqualTo(now.plus(Duration.ofMinutes(10)));
        assertThat(keep.read(BOSS).devices()).singleElement().returns(3L, DeviceKey::uses);

        told.clear();
        final KeepBackupsUseCase.Ready ready = keep.make(BOSS, "copia.p7m");
        assertThat(told).containsExactly("BACKUP_MADE boss", "BACKUP_MADE admin");
        assertThat(keep.read(BOSS).nextAt()).isNull();
        keep.delivered(ready.copy());
        assertThat(keep.read(BOSS)).satisfies(state -> {
            assertThat(state.permitUntil()).isNull();
            assertThat(state.nextAt()).isEqualTo(now.plus(Duration.ofDays(1)));
        });
        assertThat(keep.history(BOSS)).satisfies(state -> {
            assertThat(state.events()).extracting(BackupEvent::kind).containsExactly(Kind.REFUSED, Kind.REFUSED,
                    Kind.DEVICE_ADDED, Kind.PERMITTED, Kind.COPY_MADE, Kind.COPY_DELIVERED);
            assertThat(state.delivered(ready.copy())).isTrue();
            assertThat(outside).isEqualTo(state.events());
            assertThat(state.people().get(WHO).displayName()).isEqualTo("Kandres");
            assertThat(state.events()).allMatch(each -> "10.0.0.1".equals(each.origin().address()));
        });
        permit();
        fails("COPY_TOO_SOON", () -> keep.make(BOSS, "copia.p7m"));
        now = now.plus(Duration.ofHours(25));
        fails("COPY_NOT_PERMITTED", () -> keep.make(BOSS, "copia.p7m"));
    }

    @Test
    void aCodeOfAWhileAgoDoesNotServe() {
        addDevice();
        now = now.plus(Duration.ofMinutes(10));
        assertThat(keep.read(BOSS).codeUntil()).isNull();
        fails("CODE_NEEDED", () -> keep.askPermit(BOSS));
        fails("CODE_NEEDED", () -> keep.askDevice(BOSS));
        fails("CODE_NEEDED", () -> keep.permit(BOSS, HANDLE, ANSWER, SIGNATURE));
        code = null;
        fails("CODE_NEEDED", () -> keep.addDevice(BOSS, "PC", true, ANSWER, KEY));
    }

    @Test
    void aDeviceNeedsANameAndTheCommitment() {
        keep.askDevice(BOSS);
        fails("INVALID_DEVICE", () -> keep.addDevice(BOSS, " ", true, ANSWER, KEY));
        fails("INVALID_DEVICE", () -> keep.addDevice(BOSS, "x".repeat(41), true, ANSWER, KEY));
        fails("INVALID_DEVICE", () -> keep.addDevice(BOSS, "PC", false, ANSWER, KEY));
        keep.addDevice(BOSS, "PC", true, ANSWER, KEY);
        fails("DEVICE_NOT_PROVED", () -> keep.addDevice(BOSS, "PC", true, ANSWER, KEY));
        keep.askDevice(BOSS);
        fails("DEVICE_NOT_PROVED", () -> keep.addDevice(BOSS, "PC", true, ANSWER, KEY));
        final DeviceKey only = stored.devices.getFirst();
        for (int each = 1; each < 5; each++) {
            stored.devices.add(only);
        }
        fails("TOO_MANY_DEVICES", () -> keep.askDevice(BOSS));
    }

    @Test
    void takingADeviceAwayOrRegrettingForbidsTheCopy() {
        addDevice();
        permit();
        keep.forbid(BOSS);
        fails("COPY_NOT_PERMITTED", () -> keep.make(BOSS, "copia.p7m"));
        permit();
        keep.removeDevice(BOSS, stored.devices.getFirst().id());
        fails("COPY_NOT_PERMITTED", () -> keep.make(BOSS, "copia.p7m"));
        fails("NOT_FOUND", () -> keep.removeDevice(BOSS, UUID.randomUUID()));
    }

    @Test
    void aCopyThatFailsLeavesNothingAndMayBeTriedAgain() {
        addDevice();
        permit();
        Mockito.when(maker.make()).thenThrow(BackupException.unavailable()).thenReturn(file);
        fails("COPY_UNAVAILABLE", () -> keep.make(BOSS, "copia.p7m"));
        assertThat(stored.events).noneMatch(each -> each.kind() == Kind.COPY_MADE);
        stored.broken = true;
        assertThatThrownBy(() -> keep.make(BOSS, "copia.p7m")).isInstanceOf(IllegalStateException.class);
        Mockito.verify(file).close();
        stored.broken = false;
        assertThat(keep.make(BOSS, "copia.p7m").file()).isSameAs(file);
        Mockito.verify(file).close();
    }

    @Test
    void anAnswerUsedAtTheSameTimeByAnotherIsRefused() {
        addDevice();
        keep.askPermit(BOSS);
        stored.late = true;
        fails("DEVICE_NOT_PROVED", () -> keep.permit(BOSS, HANDLE, ANSWER, SIGNATURE));
        assertThat(keep.read(BOSS).permitUntil()).isNull();
    }

    @Test
    void theAppApprovesOnlyWhatTheComputerInFrontOfThemAsked() {
        addDevice();
        final CopyRequest asked = keep.request(BOSS);
        assertThat(asked.number()).matches("[0-9]{4}");
        assertThat(keep.read(BOSS).request()).isEqualTo(asked);
        window = "thief";
        assertThat(keep.read(BOSS).request()).isNull();
        window = null;
        assertThat(keep.waiting(BOSS)).contains(asked);
        fails("REQUEST_ENDED", () -> keep.approve(BOSS, UUID.randomUUID(), asked.number(), HANDLE, ANSWER, SIGNATURE));
        keep.askApproval(BOSS);
        keep.approve(BOSS, asked.id(), " " + asked.number(), HANDLE, ANSWER, SIGNATURE);
        assertThat(keep.waiting(BOSS)).isEmpty();
        // Neither the app nor another window of the same account gets the copy.
        fails("ONLY_IN_THE_WEB", () -> keep.make(BOSS, "x"));
        window = "thief";
        assertThat(keep.read(BOSS).permitUntil()).isNull();
        fails("COPY_NOT_PERMITTED", () -> keep.make(BOSS, "x"));
        window = "mine";
        assertThat(keep.read(BOSS).permitUntil()).isNotNull();
        assertThat(keep.make(BOSS, "x").copy().device()).isEqualTo("PC de la oficina");
    }

    @Test
    void whoGuessesTheNumberIsStoppedAndToldOn() {
        addDevice();
        told.clear();
        final UUID asked = keep.request(BOSS).id();
        for (int time = 0; time < 3; time++) {
            keep.askApproval(BOSS);
            fails("WRONG_NUMBER", () -> keep.approve(BOSS, asked, "no", HANDLE, ANSWER, SIGNATURE));
        }
        fails("REQUEST_ENDED", () -> keep.approve(BOSS, asked, "no", HANDLE, ANSWER, SIGNATURE));
        assertThat(told).containsExactly("BACKUP_REFUSED boss", "BACKUP_REFUSED admin");
        for (int time = 0; time < 2; time++) {
            fails("DEVICE_NOT_PROVED", () -> keep.permit(BOSS, HANDLE, ANSWER, SIGNATURE));
        }
        fails("BACKUP_LOCKED", () -> keep.askPermit(BOSS));
        fails("BACKUP_LOCKED", () -> keep.request(BOSS));
        fails("BACKUP_LOCKED", () -> keep.permit(BOSS, HANDLE, ANSWER, SIGNATURE));
        now = now.plus(Duration.ofHours(2));
        code = now;
        assertThat(keep.request(BOSS)).isNotNull();
        keep.cancel(BOSS);
        assertThat(keep.waiting(BOSS)).isEmpty();
    }

    @Test
    void aNewDeviceWaitsUnlessAnotherOneVouchesForIt() {
        addDevice();
        keep.removeDevice(BOSS, stored.devices.getFirst().id());
        keep.askDevice(BOSS);
        keep.addDevice(BOSS, "Ajeno", true, ANSWER, KEY);
        keep.askPermit(BOSS);
        fails("DEVICE_WAITING", () -> keep.permit(BOSS, HANDLE, ANSWER, SIGNATURE));
        now = now.plus(Duration.ofHours(24));
        code = now;
        permit();
        keep.askDevice(BOSS);
        keep.addDevice(BOSS, "Celular", true, ANSWER, KEY);
        assertThat(stored.devices.getLast().usableFrom()).isEqualTo(now);
    }

    @Test
    void nobodyElseComesNear() {
        final List<Runnable> all = List.of(() -> keep.read("pastor"), () -> keep.request("pastor"),
                () -> keep.waiting("pastor"), () -> keep.askApproval("pastor"), () -> keep.cancel("pastor"),
                () -> keep.approve("pastor", WHO, "1", HANDLE, ANSWER, SIGNATURE),
                () -> keep.history("pastor"), () -> keep.askDevice("pastor"),
                () -> keep.addDevice("pastor", "PC", true, ANSWER, KEY), () -> keep.askPermit("pastor"),
                () -> keep.permit("pastor", HANDLE, ANSWER, SIGNATURE), () -> keep.forbid("pastor"),
                () -> keep.removeDevice("pastor", WHO), () -> keep.make("pastor", "x"));
        all.forEach(each -> assertThatThrownBy(each::run).isInstanceOf(BackupException.class));
        Mockito.verifyNoInteractions(maker);
    }

    private void addDevice() {
        keep.askDevice(BOSS);
        keep.addDevice(BOSS, " PC de la oficina ", true, ANSWER, KEY);
        assertThat(stored.devices.getLast().name()).isEqualTo("PC de la oficina");
    }

    private void permit() {
        keep.askPermit(BOSS);
        keep.permit(BOSS, HANDLE, ANSWER, SIGNATURE);
    }

    private static void fails(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(DomainException.class).extracting("code").isEqualTo(code);
    }

    private static final class Stored implements BackupRepository {
        private final List<DeviceKey> devices = new ArrayList<>();
        private final Map<Purpose, byte[]> challenges = new EnumMap<>(Purpose.class);
        private final Map<UUID, Permission> permits = new HashMap<>();
        private final List<BackupEvent> events = new ArrayList<>();
        private CopyRequest request;
        private boolean broken;
        private boolean late;

        @Override
        public List<DeviceKey> findDevices(UUID accountId) {
            return List.copyOf(devices);
        }

        @Override
        public boolean addDevice(DeviceKey device) {
            return devices.stream().noneMatch(each -> each.name().equals(device.name())) && devices.add(device);
        }

        @Override
        public boolean used(DeviceKey device, long uses, Instant at) {
            devices.replaceAll(each -> new DeviceKey(each.id(), each.accountId(), each.name(), each.handle(),
                    each.key(), uses, each.createdAt(), each.usableFrom(), at));
            return !late;
        }

        @Override
        public boolean removeDevice(UUID accountId, UUID id) {
            return devices.removeIf(each -> each.id().equals(id));
        }

        @Override
        public void ask(UUID accountId, Purpose purpose, byte[] challenge, Instant until) {
            challenges.put(purpose, challenge);
        }

        @Override
        public Optional<byte[]> takeChallenge(UUID accountId, Purpose purpose, Instant now) {
            return Optional.ofNullable(challenges.remove(purpose));
        }

        @Override
        public void permit(UUID accountId, Permission permission) {
            permits.put(accountId, permission);
        }

        @Override
        public Optional<Permission> findPermit(UUID accountId, Instant now) {
            return Optional.ofNullable(permits.get(accountId)).filter(each -> now.isBefore(each.until()));
        }

        @Override
        public Optional<Permission> takePermit(UUID accountId, String window, Instant now) {
            final Optional<Permission> found = findPermit(accountId, now).filter(each -> each.window().equals(window));
            found.ifPresent(each -> permits.remove(accountId));
            return found;
        }

        @Override
        public void forbid(UUID accountId) {
            permits.remove(accountId);
        }

        @Override
        public void ask(CopyRequest asked) {
            request = asked;
        }

        @Override
        public Optional<CopyRequest> findRequest(UUID accountId, Instant now) {
            return Optional.ofNullable(request).filter(each -> now.isBefore(each.until()));
        }

        @Override
        public void wrongNumber(UUID id) {
            request = new CopyRequest(id, request.accountId(), request.number(), request.window(), request.origin(),
                    request.askedAt(), request.until(), request.wrong() + 1);
        }

        @Override
        public boolean endRequest(UUID id) {
            final boolean here = request != null;
            request = null;
            return here;
        }

        @Override
        public boolean hadDevices(UUID accountId) {
            return events.stream().anyMatch(each -> each.kind() == Kind.DEVICE_ADDED);
        }

        @Override
        public int countRefused(UUID accountId, Instant since) {
            return (int) events.stream().filter(each -> each.kind() == Kind.REFUSED && each.at().isAfter(since))
                    .count();
        }

        @Override
        public void write(BackupEvent event) {
            if (broken) {
                throw new IllegalStateException("database");
            }
            events.add(event);
        }

        @Override
        public Optional<Instant> lastDelivery() {
            return events.stream().filter(each -> each.kind() == Kind.COPY_DELIVERED).map(BackupEvent::at)
                    .reduce((one, two) -> two);
        }

        @Override
        public List<BackupEvent> findLast(int most) {
            return List.copyOf(events);
        }
    }
}
