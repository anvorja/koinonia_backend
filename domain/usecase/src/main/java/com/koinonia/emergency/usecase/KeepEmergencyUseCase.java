package com.koinonia.emergency.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Pastors;
import com.koinonia.access.Pastors.Pastor;
import com.koinonia.access.People;
import com.koinonia.emergency.model.Emergency;
import com.koinonia.emergency.model.EmergencyEvent;
import com.koinonia.emergency.model.EmergencyException;
import com.koinonia.emergency.model.Mission;
import com.koinonia.emergency.model.gateways.EmergencyRepository;
import com.koinonia.emergency.model.gateways.HelpRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.volunteers.Responders;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What the other use cases of this module share: who is who, and that every change leaves a trace and is told. */
public class KeepEmergencyUseCase {
    private static final ZoneId CHURCH = ZoneId.of("America/Bogota");

    private final People people;
    private final Pastors pastors;
    private final Responders responders;
    private final Consents consents;
    private final MinorRecords records;
    private final Safeguards safeguards;
    private final EmergencyRepository emergencies;
    private final HelpRepository help;
    private final Notices notices;
    private final Clock clock;

    public KeepEmergencyUseCase(People people, Pastors pastors, Responders responders, Consents consents,
                                MinorRecords records, Safeguards safeguards, EmergencyRepository emergencies,
                                HelpRepository help, Notices notices, Clock clock) {
        this.people = people;
        this.pastors = pastors;
        this.responders = responders;
        this.consents = consents;
        this.records = records;
        this.safeguards = safeguards;
        this.emergencies = emergencies;
        this.help = help;
        this.notices = notices;
        this.clock = clock;
    }

    Instant now() {
        return clock.instant();
    }

    LocalDate today() {
        return LocalDate.ofInstant(now(), CHURCH);
    }

    UUID caller(String subject) {
        return people.caller(subject).id();
    }

    /** To look only: also who runs the platform. */
    UUID reader(String subject) {
        final UUID caller = caller(subject);
        if (!people.mayLook(subject)) {
            throw EmergencyException.onlyCommunity();
        }
        return caller;
    }

    UUID requireCommunity(String subject) {
        final UUID caller = caller(subject);
        if (!people.isInCommunity(caller)) {
            throw EmergencyException.onlyCommunity();
        }
        return caller;
    }

    Optional<Need> need(UUID accountId) {
        if (!consents.given(accountId).contains(Purpose.PERSONAL_DATA)) {
            return Optional.of(Need.CONSENT);
        }
        return records.isAdult(accountId) ? Optional.empty() : Optional.of(Need.ADULT);
    }

    UUID requireReady(String subject) {
        final UUID caller = requireCommunity(subject);
        need(caller).ifPresent(need -> {
            throw EmergencyException.notReady(need.message);
        });
        return caller;
    }

    /** Call it before {@link #change}: withdrawing the consent goes in that order too. */
    void holdConsent(UUID accountId) {
        if (!consents.givenUntilCommit(accountId).contains(Purpose.PERSONAL_DATA)) {
            throw EmergencyException.notReady(Need.CONSENT.message);
        }
    }

    /** Only the pastors, not the super administrator: these are private things of the people. */
    private List<UUID> pastorIds() {
        return pastors.all().stream().filter(Pastor::readsPrivate).map(Pastor::id).toList();
    }

    boolean isPastor(UUID accountId) {
        return pastorIds().contains(accountId);
    }

    boolean mayOpen(UUID accountId) {
        return isPastor(accountId) || isTrusted(accountId);
    }

    boolean isTrusted(UUID accountId) {
        return responders.leaders(today()).contains(accountId) && people.isInCommunity(accountId);
    }

    List<UUID> trusted() {
        return responders.leaders(today()).stream().filter(people::isInCommunity).toList();
    }

    boolean isResponsible(UUID accountId, UUID emergencyId) {
        return isPastor(accountId)
                || isTrusted(accountId) && emergencies.findTeam(emergencyId).contains(accountId);
    }

    /** A pastor needs the second factor here, as in the rest of the office. */
    UUID requirePastor(String subject) {
        final Pastor pastor = pastors.pastor(subject);
        if (!pastor.readsPrivate()) {
            throw EmergencyException.onlyResponsible();
        }
        return pastor.id();
    }

    UUID requireOpener(String subject) {
        final UUID caller = caller(subject);
        if (isPastor(caller)) {
            return requirePastor(subject);
        }
        if (!isTrusted(caller)) {
            throw EmergencyException.onlyResponsible();
        }
        return caller;
    }

    UUID requireResponsible(String subject, UUID emergencyId) {
        final UUID caller = requireOpener(subject);
        if (!isResponsible(caller, emergencyId)) {
            throw EmergencyException.onlyResponsible();
        }
        return caller;
    }

    /** The pastors and who they let in for this one. */
    List<UUID> responsible(UUID emergencyId) {
        return Stream.concat(pastorIds().stream(),
                emergencies.findTeam(emergencyId).stream().filter(this::isTrusted)).distinct().toList();
    }

    /** Holds the emergency until the transaction ends. */
    Emergency change(UUID emergencyId) {
        return emergencies.findForChange(emergencyId).filter(Emergency::isOpen)
                .orElseThrow(EmergencyException::notFound);
    }

    List<UUID> helpers() {
        return responders.helpers(today()).stream().filter(people::isInCommunity).filter(records::isAdult).toList();
    }

    boolean mayGo(UUID helper, UUID toWhom) {
        return responders.mayHelpUntilCommit(helper, today()) && people.isInCommunity(helper)
                && records.isAdult(helper) && !safeguards.areApart(helper, toWhom);
    }

    Optional<Mission> openMission(UUID emergencyId, UUID accountId) {
        return help.findMissions(emergencyId).stream()
                .filter(each -> each.isOpen() && each.accountId().equals(accountId)).findFirst();
    }

    /** Whoever was going is told, except who did it. */
    void cancel(Mission mission, UUID by) {
        save(mission.cancel(), EmergencyEvent.Kind.CANCELLED, by);
        tell(NoticeKind.EMERGENCY_CHANGED, mission.helpers(), by);
    }

    void save(Mission mission, EmergencyEvent.Kind kind, UUID by) {
        if (!help.update(mission)) {
            throw EmergencyException.changed();
        }
        log(mission.emergencyId(), kind, by);
    }

    void log(UUID emergencyId, EmergencyEvent.Kind kind, UUID by) {
        emergencies.log(new EmergencyEvent(emergencyId, kind, by, now()));
    }

    void tell(NoticeKind kind, Collection<UUID> whom, UUID by) {
        final List<UUID> others = whom.stream().filter(each -> !each.equals(by)).toList();
        if (!others.isEmpty()) {
            notices.send(kind, others);
        }
    }

    Map<UUID, Identity> names(Collection<UUID> accounts) {
        return people.findAll(accounts.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
    }

    public enum Need {
        CONSENT("Primero activa «Guardar mis datos» en Privacidad. Si estás en peligro, llama al 123."),
        ADULT("Un adulto responde por los menores de edad. Si estás en peligro, llama al 123.");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }
}
