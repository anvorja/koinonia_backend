package com.koinonia.family.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Quotas;
import com.koinonia.family.model.FamilyException;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Who may take part: verified adults that let the church keep their data. Minors never do it by themselves. */
public class MeetFamilyUseCase {
    private final People people;
    private final Protection protection;
    private final Quotas quotas;
    private final Consents consents;
    private final Safeguards safeguards;
    private final MinorRecords records;

    public MeetFamilyUseCase(People people, Protection protection, Quotas quotas, Consents consents,
                             Safeguards safeguards, MinorRecords records) {
        this.people = people;
        this.protection = protection;
        this.quotas = quotas;
        this.consents = consents;
        this.safeguards = safeguards;
        this.records = records;
    }

    /** What this person still has to do; empty when nothing. */
    public Optional<Need> need(String subject) {
        return need(people.caller(subject).id());
    }

    UUID caller(String subject) {
        return people.caller(subject).id();
    }

    UUID requireReady(String subject) {
        final UUID caller = caller(subject);
        need(caller).ifPresent(need -> {
            throw FamilyException.notReady(need.message);
        });
        return caller;
    }

    /** Every request to another person counts for the daily limit. */
    void count(String subject) {
        quotas.askFamily(subject);
    }

    /** @throws FamilyException the same one for whoever does not exist, cannot take part or is blocked */
    UUID findByCode(String subject, UUID caller, String code) {
        count(subject);
        if (safeguards.isProfileHidden(caller)) {
            throw FamilyException.personNotFound();
        }
        final UUID found = protection.findByCode(code == null ? "" : code.strip()).map(Identity::id)
                .orElseThrow(FamilyException::personNotFound);
        if (found.equals(caller)) {
            throw FamilyException.invalid("Ese es tu propio código. Escribe el de la otra persona.");
        }
        if (need(found).isPresent() || safeguards.areApart(caller, found)) {
            throw FamilyException.personNotFound();
        }
        return found;
    }

    /** Nobody withdraws theirs until the transaction ends. Always in the same order, so two never wait forever. */
    void holdConsents(UUID... accounts) {
        for (final UUID account : Stream.of(accounts).distinct().sorted().toList()) {
            if (!consents.givenUntilCommit(account).contains(Purpose.PERSONAL_DATA)) {
                throw FamilyException.changed();
            }
        }
    }

    /** Names of those whom this person may still see: in the community, and not blocked. */
    Map<UUID, Identity> names(UUID caller, List<UUID> others) {
        final List<UUID> seen = others.stream().distinct()
                .filter(each -> people.isInCommunity(each) && !safeguards.areApart(caller, each)).toList();
        return people.findAll(seen).stream().collect(Collectors.toMap(Identity::id, Function.identity()));
    }

    private Optional<Need> need(UUID accountId) {
        if (!people.isInCommunity(accountId)) {
            return Optional.of(Need.VERIFICATION);
        }
        if (!consents.given(accountId).contains(Purpose.PERSONAL_DATA)) {
            return Optional.of(Need.CONSENT);
        }
        return records.isAdult(accountId) ? Optional.empty() : Optional.of(Need.ADULT);
    }

    public enum Need {
        VERIFICATION("Esto se abre cuando la iglesia verifica tu cuenta."),
        CONSENT("Primero activa «Guardar mis datos» en Privacidad."),
        ADULT("Esto es para mayores de edad. Escribe tu fecha de nacimiento en «Tus datos».");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }
}
