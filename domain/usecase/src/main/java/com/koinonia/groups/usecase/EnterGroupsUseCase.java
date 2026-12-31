package com.koinonia.groups.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Quotas;
import com.koinonia.groups.model.GroupException;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Who may take part: verified adults that let the church keep their data, because they meet in a home. */
public class EnterGroupsUseCase {
    private final People people;
    private final Protection protection;
    private final Quotas quotas;
    private final Consents consents;
    private final Safeguards safeguards;
    private final MinorRecords records;

    public EnterGroupsUseCase(People people, Protection protection, Quotas quotas, Consents consents,
                              Safeguards safeguards, MinorRecords records) {
        this.people = people;
        this.protection = protection;
        this.quotas = quotas;
        this.consents = consents;
        this.safeguards = safeguards;
        this.records = records;
    }

    UUID caller(String subject) {
        return people.caller(subject).id();
    }

    /** To look only: also who runs the platform. */
    UUID reader(String subject) {
        final UUID caller = caller(subject);
        if (!people.mayLook(subject)) {
            throw GroupException.onlyCommunity();
        }
        return caller;
    }

    UUID requireCommunity(String subject) {
        final UUID caller = caller(subject);
        if (!people.isInCommunity(caller)) {
            throw GroupException.onlyCommunity();
        }
        return caller;
    }

    UUID requireReady(String subject) {
        final UUID caller = requireCommunity(subject);
        need(caller).ifPresent(need -> {
            throw GroupException.notReady(need.message);
        });
        return caller;
    }

    /** What this person still has to do before proposing or joining one; empty when nothing. */
    Optional<Need> need(UUID accountId) {
        if (!consents.given(accountId).contains(Purpose.PERSONAL_DATA)) {
            return Optional.of(Need.CONSENT);
        }
        return records.isAdult(accountId) ? Optional.empty() : Optional.of(Need.ADULT);
    }

    /** With the birth date that is known. Unknown is no. */
    boolean isAdult(UUID accountId) {
        return records.isAdult(accountId);
    }

    void count(String subject) {
        quotas.askGroup(subject);
    }

    /** @throws GroupException the same one for whoever does not exist, cannot host or is blocked */
    UUID findHost(UUID caller, String code) {
        final UUID found = findPerson(code);
        if (found.equals(caller)) {
            throw GroupException.invalid("Ese es tu propio código. Si es en tu casa, elige «En mi casa».");
        }
        if (!isReady(found) || safeguards.areApart(caller, found)) {
            throw GroupException.personNotFound();
        }
        return found;
    }

    /** @throws GroupException the same one for whoever does not exist and for whoever cannot lead */
    UUID findLeader(UUID caller, String code) {
        final UUID found = findPerson(code);
        if (found.equals(caller)) {
            throw GroupException.ownLeadership();
        }
        if (!isReady(found)) {
            throw GroupException.personNotFound();
        }
        return found;
    }

    /** Whoever plans may name anyone who can, also themselves. */
    UUID findReady(String code) {
        final UUID found = findPerson(code);
        if (!isReady(found)) {
            throw GroupException.personNotFound();
        }
        return found;
    }

    private UUID findPerson(String code) {
        return protection.findByCode(code == null ? "" : code.strip()).map(Identity::id)
                .orElseThrow(GroupException::personNotFound);
    }

    private boolean isReady(UUID accountId) {
        return people.isInCommunity(accountId) && need(accountId).isEmpty();
    }

    /**
     * Nobody withdraws theirs until the transaction ends. Call it before locking a group: withdrawing goes in that
     * order too, so two never wait for each other.
     */
    void holdConsents(UUID... accounts) {
        for (final UUID account : Stream.of(accounts).distinct().sorted().toList()) {
            if (!consents.givenUntilCommit(account).contains(Purpose.PERSONAL_DATA)) {
                throw GroupException.changed();
            }
        }
    }

    boolean isInCommunity(UUID accountId) {
        return people.isInCommunity(accountId);
    }

    Set<UUID> inCommunity(Collection<UUID> accounts) {
        return people.inCommunity(accounts);
    }

    /** Of these people, those who belong and have nothing left to do before taking part. */
    Set<UUID> ready(Collection<UUID> accounts) {
        final Map<UUID, Set<Purpose>> given = consents.givenBy(accounts);
        return people.inCommunity(accounts).stream().filter(each -> given.get(each).contains(Purpose.PERSONAL_DATA))
                .filter(records::isAdult).collect(Collectors.toSet());
    }

    boolean areApart(UUID one, UUID other) {
        return other != null && !one.equals(other) && safeguards.areApart(one, other);
    }

    Map<UUID, Identity> names(Collection<UUID> accounts) {
        final List<UUID> asked = accounts.stream().distinct().toList();
        return people.findAll(asked).stream().collect(Collectors.toMap(Identity::id, Function.identity()));
    }

    public enum Need {
        CONSENT("Primero activa «Guardar mis datos» en Privacidad."),
        ADULT("Los grupos se reúnen en casas, por eso son para mayores de edad. Escribe tu fecha de nacimiento en "
                + "«Tus datos».");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }
}
