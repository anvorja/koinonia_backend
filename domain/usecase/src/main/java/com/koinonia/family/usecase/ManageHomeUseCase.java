package com.koinonia.family.usecase;

import com.koinonia.access.Identity;
import com.koinonia.family.model.FamilyException;
import com.koinonia.family.model.Home;
import com.koinonia.family.model.HomeMember;
import com.koinonia.family.model.HomeStay;
import com.koinonia.family.model.Minor;
import com.koinonia.family.model.MinorStatus;
import com.koinonia.family.model.gateways.HomeRepository;
import com.koinonia.family.model.gateways.MinorRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.MinorRecords;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Who lives with whom. Everyone enters because they want to and leaves whenever they want: nobody is in charge. */
public class ManageHomeUseCase {
    private final MeetFamilyUseCase meet;
    private final HomeRepository homes;
    private final MinorRepository minors;
    private final MinorRecords records;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageHomeUseCase(MeetFamilyUseCase meet, HomeRepository homes, MinorRepository minors,
                             MinorRecords records, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.meet = meet;
        this.homes = homes;
        this.minors = minors;
        this.records = records;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public View view(String subject) {
        final UUID caller = meet.caller(subject);
        final List<HomeMember> own = homes.findByAccount(caller);
        final List<HomeMember> waiting = own.stream().filter(each -> !each.active()).toList();
        final Map<UUID, Identity> inviters =
                meet.names(caller, waiting.stream().map(HomeMember::invitedBy).toList());
        final List<Invitation> invitations = waiting.stream().filter(each -> inviters.containsKey(each.invitedBy()))
                .flatMap(each -> homes.findById(each.homeId()).stream().map(home -> new Invitation(each.id(),
                        home.name(), inviters.get(each.invitedBy()).displayName()))).toList();
        return new View(own.stream().filter(HomeMember::active).findFirst()
                .flatMap(each -> homes.findById(each.homeId())).map(home -> lived(caller, home)), invitations);
    }

    public void open(String subject, String name) {
        final UUID caller = meet.requireReady(subject);
        final Home home = Home.open(name);
        unitOfWork.run(() -> {
            meet.holdConsents(caller);
            if (ownPlace(caller).isPresent()) {
                throw livesElsewhere();
            }
            homes.open(home);
            return enter(HomeMember.founder(home.id(), caller, clock.instant()));
        });
    }

    /** Any adult of the home: nobody is in charge. */
    public void rename(String subject, String name) {
        final UUID caller = meet.requireReady(subject);
        final UUID homeId = ownPlace(caller).orElseThrow(FamilyException::notFound).homeId();
        unitOfWork.run(() -> {
            final Home next = lockOwn(caller, homeId).rename(name);
            homes.rename(next);
            return next;
        });
    }

    public void invite(String subject, String code) {
        final UUID caller = meet.requireReady(subject);
        final UUID homeId = ownPlace(caller).orElseThrow(FamilyException::notFound).homeId();
        final UUID other = meet.findByCode(subject, caller, code);
        unitOfWork.run(() -> {
            meet.holdConsents(caller, other);
            requireRoom(caller, homeId);
            final HomeMember invited = enter(HomeMember.invited(homeId, other, caller, clock.instant()));
            notices.send(NoticeKind.HOME_INVITED, List.of(other));
            return invited;
        });
    }

    /** Only the person who represents the minor, once the office confirmed it. */
    public void bring(String subject, UUID minorId) {
        final UUID caller = meet.requireReady(subject);
        final UUID homeId = ownPlace(caller).orElseThrow(FamilyException::notFound).homeId();
        unitOfWork.run(() -> {
            meet.holdConsents(caller);
            requireRoom(caller, homeId);
            final UUID recordId = minors.findById(minorId).filter(each -> each.representative().equals(caller)
                            && each.status() == MinorStatus.CONFIRMED).flatMap(each -> records.find(each.recordId()))
                    .orElseThrow(FamilyException::notFound).id();
            // Both parents may represent the same minor.
            if (homes.findMembers(homeId).stream().anyMatch(each -> recordOf(each).filter(recordId::equals)
                    .isPresent())) {
                throw FamilyException.alreadyThere("Ya está en este hogar.");
            }
            return enter(HomeMember.minor(homeId, minorId, caller, clock.instant()));
        });
    }

    public void answer(String subject, UUID invitationId, boolean accepted) {
        final UUID caller = accepted ? meet.requireReady(subject) : meet.caller(subject);
        unitOfWork.run(() -> {
            final HomeMember invitation = homes.findByAccount(caller).stream()
                    .filter(each -> each.id().equals(invitationId) && !each.active()).findFirst()
                    .orElseThrow(FamilyException::notFound);
            if (!accepted) {
                homes.remove(invitationId);
                return invitation;
            }
            meet.holdConsents(caller);
            homes.lock(invitation.homeId()).orElseThrow(FamilyException::changed);
            if (ownPlace(caller).isPresent() || !homes.activate(invitationId, clock.instant())) {
                throw livesElsewhere();
            }
            return invitation;
        });
    }

    /** Takes out the caller, a minor they brought, or an invitation they sent. Nobody takes out another adult. */
    public void remove(String subject, UUID memberId) {
        final UUID caller = meet.caller(subject);
        unitOfWork.run(() -> {
            final UUID homeId = ownPlace(caller).orElseThrow(FamilyException::notFound).homeId();
            final Home home = homes.lock(homeId).orElseThrow(FamilyException::notFound);
            final HomeMember member = homes.findMembers(homeId).stream().filter(each -> each.id().equals(memberId))
                    .findFirst().orElseThrow(FamilyException::notFound);
            if (caller.equals(member.accountId())) {
                homes.keep(HomeStay.of(member, home, clock.instant()));
                leave(member);
            } else if (caller.equals(member.invitedBy()) && (!member.active() || member.minorId() != null)) {
                homes.remove(memberId);
            } else {
                throw FamilyException.notFound();
            }
            return member;
        });
    }

    /** In the current transaction. */
    void forget(UUID accountId) {
        homes.findByAccount(accountId).forEach(each -> homes.lock(each.homeId()).ifPresent(home -> leave(each)));
        homes.deleteStays(accountId);
    }

    private void leave(HomeMember member) {
        homes.removeBroughtBy(member.homeId(), member.accountId());
        homes.remove(member.id());
        homes.deleteIfEmpty(member.homeId());
    }

    private Lived lived(UUID caller, Home home) {
        final List<HomeMember> all = homes.findMembers(home.id());
        final Map<UUID, Identity> names = meet.names(caller,
                all.stream().map(HomeMember::accountId).filter(each -> each != null).toList());
        final Map<UUID, UUID> own = minors.findByRepresentative(caller).stream()
                .filter(each -> each.recordId() != null)
                .collect(Collectors.toMap(Minor::recordId, Minor::id, (one, other) -> one));
        final Instant since = all.stream().filter(each -> caller.equals(each.accountId())).map(HomeMember::since)
                .findFirst().orElse(null);
        return new Lived(home.name(), since, all.stream().flatMap(each -> nameOf(each, names)
                .map(name -> new Resident(each.id(), name, each.minorId() != null,
                        recordOf(each).map(own::get).orElse(null), each.active(),
                        caller.equals(each.accountId()), caller.equals(each.accountId())
                        || caller.equals(each.invitedBy()) && (each.minorId() != null || !each.active())))
                .stream()).toList());
    }

    private Optional<String> nameOf(HomeMember member, Map<UUID, Identity> names) {
        return member.minorId() == null ? Optional.ofNullable(names.get(member.accountId())).map(Identity::displayName)
                : recordOf(member).flatMap(records::find)
                        // The rest of the name is not needed at home.
                        .map(record -> record.legalName().split(" ")[0]);
    }

    private Optional<UUID> recordOf(HomeMember member) {
        return Optional.ofNullable(member.minorId()).flatMap(minors::findById).map(Minor::recordId);
    }

    private Optional<HomeMember> ownPlace(UUID caller) {
        return homes.findByAccount(caller).stream().filter(HomeMember::active).findFirst();
    }

    private void requireRoom(UUID caller, UUID homeId) {
        lockOwn(caller, homeId);
        if (homes.findMembers(homeId).size() >= Home.MAX_MEMBERS) {
            throw FamilyException.tooMany(Home.MAX_MEMBERS);
        }
    }

    private Home lockOwn(UUID caller, UUID homeId) {
        return homes.lock(homeId)
                .filter(home -> ownPlace(caller).filter(each -> each.homeId().equals(home.id())).isPresent())
                .orElseThrow(FamilyException::changed);
    }

    private HomeMember enter(HomeMember member) {
        if (!homes.add(member)) {
            throw FamilyException.alreadyThere("Ya está en este hogar o ya le llegó tu invitación.");
        }
        return member;
    }

    private static FamilyException livesElsewhere() {
        return FamilyException.alreadyThere("Ya estás en un hogar. Sal de él antes de entrar a otro.");
    }

    public record View(Optional<Lived> home, List<Invitation> invitations) {
    }

    /** @param since since when the caller lives there; the others do not see it */
    public record Lived(String name, Instant since, List<Resident> residents) {
    }

    /**
     * @param minorId   which of the minors that the caller represents this is, or {@code null}
     * @param removable the caller may take them out
     */
    public record Resident(UUID id, String name, boolean minor, UUID minorId, boolean active, boolean self,
                           boolean removable) {
    }

    public record Invitation(UUID id, String home, String by) {
    }
}
