package com.koinonia.talents.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.talents.model.Connection;
import com.koinonia.talents.model.ConnectionStatus;
import com.koinonia.talents.model.Talent;
import com.koinonia.talents.model.TalentException;
import com.koinonia.talents.model.gateways.ConnectionRepository;
import com.koinonia.talents.model.gateways.TalentRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Nobody gets the phone of another person unless that person gives it. */
public class ConnectPeopleUseCase {
    static final int SHOWN = 200;

    private final People people;
    private final Quotas quotas;
    private final CommunityProfiles profiles;
    private final Safeguards safeguards;
    private final FindTalentsUseCase findTalents;
    private final TalentRepository talents;
    private final ConnectionRepository connections;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ConnectPeopleUseCase(People people, Quotas quotas, CommunityProfiles profiles, Safeguards safeguards,
                                FindTalentsUseCase findTalents, TalentRepository talents,
                                ConnectionRepository connections, Notices notices, UnitOfWork unitOfWork,
                                Clock clock) {
        this.people = people;
        this.quotas = quotas;
        this.profiles = profiles;
        this.safeguards = safeguards;
        this.findTalents = findTalents;
        this.talents = talents;
        this.connections = connections;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Contact> list(String subject) {
        final UUID caller = people.caller(subject).id();
        final List<Connection> all = connections.findByPerson(caller, SHOWN).stream()
                .filter(each -> !safeguards.areApart(caller, each.other(caller))).toList();
        final Map<UUID, Identity> names = people.findAll(all.stream().map(each -> each.other(caller)).distinct()
                .toList()).stream().collect(Collectors.toMap(Identity::id, Function.identity()));
        return all.stream().filter(each -> names.containsKey(each.other(caller)))
                .map(each -> contact(caller, each, names.get(each.other(caller))))
                // Someone who left the community cannot reach anyone.
                .filter(each -> each.sent() || each.reachable()
                        || each.connection().status() != ConnectionStatus.PENDING).toList();
    }

    public void ask(String subject, UUID talentId, String message, boolean sharesPhone) {
        final UUID caller = findTalents.requireCommunity(subject);
        final Talent talent = talents.findById(talentId)
                .filter(found -> findTalents.visibleTo(caller, found.accountId()).isPresent())
                .orElseThrow(TalentException::notFound);
        // The other person has to know who writes. It also keeps minors out.
        if (profiles.visible(caller).isEmpty()) {
            throw TalentException.profileNeeded();
        }
        requirePhone(caller, sharesPhone);
        final Connection connection = Connection.ask(caller, talent, message, sharesPhone,
                connections.findBetween(caller, talent.accountId()), clock.instant());
        quotas.askForContact(subject);
        unitOfWork.run(() -> {
            if (!connections.add(connection)) {
                throw TalentException.changed();
            }
            notices.send(NoticeKind.CONTACT_ASKED, List.of(connection.to()));
            return connection;
        });
    }

    public void answer(String subject, UUID id, boolean accepted, String text, boolean sharesPhone) {
        final UUID caller = people.caller(subject).id();
        final Connection current = find(caller, id);
        requirePhone(caller, accepted && sharesPhone);
        final Connection next = current.answer(caller, accepted, text, sharesPhone, clock.instant());
        unitOfWork.run(() -> {
            save(current, next);
            notices.send(NoticeKind.CONTACT_ANSWERED, List.of(current.from()));
            return next;
        });
    }

    public void end(String subject, UUID id) {
        final UUID caller = people.caller(subject).id();
        final Connection current = find(caller, id);
        save(current, current.end(caller, clock.instant()));
    }

    /** @param done {@code null} to say nothing */
    public void result(String subject, UUID id, Boolean done) {
        final UUID caller = people.caller(subject).id();
        connections.saveResult(find(caller, id).result(caller, done), caller);
    }

    private Contact contact(UUID caller, Connection connection, Identity other) {
        final boolean reachable = profiles.visible(other.id()).isPresent();
        return new Contact(connection, caller.equals(connection.from()), other, reachable,
                reachable && connection.showsPhoneTo(caller) ? profiles.phone(other.id()).orElse(null) : null);
    }

    private Connection find(UUID caller, UUID id) {
        return connections.findById(id)
                .filter(each -> caller.equals(each.from()) || caller.equals(each.to()))
                .filter(each -> !safeguards.areApart(each.from(), each.to()))
                .orElseThrow(TalentException::connectionNotFound);
    }

    private void save(Connection before, Connection after) {
        if (!connections.update(after, before.status())) {
            throw TalentException.changed();
        }
    }

    private void requirePhone(UUID caller, boolean shares) {
        if (shares && profiles.phone(caller).isEmpty()) {
            throw TalentException.phoneNeeded();
        }
    }

    /**
     * @param sent      the caller asked for it
     * @param reachable the other person still shows their profile
     * @param phone     only while the other person shares it
     */
    public record Contact(Connection connection, boolean sent, Identity other, boolean reachable, String phone) {
    }
}
