package com.koinonia.privacy.usecase;

import com.koinonia.access.People;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.privacy.Purpose;
import com.koinonia.privacy.model.ConsentEvent;
import com.koinonia.privacy.model.ConsentEvent.Origin;
import com.koinonia.privacy.model.PrivacyChoices;
import com.koinonia.privacy.model.gateways.ConsentRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/** Each person decides only about themselves. */
public class DecidePrivacyUseCase {
    private final People people;
    private final ConsentRepository consents;
    private final CheckConsentsUseCase checkConsents;
    private final List<PersonalDataHolder> holders;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public DecidePrivacyUseCase(People people, ConsentRepository consents, CheckConsentsUseCase checkConsents,
                                List<PersonalDataHolder> holders, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.consents = consents;
        this.checkConsents = checkConsents;
        this.holders = holders;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public PrivacyChoices view(String subject) {
        return checkConsents.choices(people.caller(subject).id());
    }

    /** @param seenVersion version of the policy the person was reading; not needed to withdraw */
    public PrivacyChoices decide(String subject, Purpose purpose, boolean granted, Integer seenVersion,
                                 Origin origin) {
        final UUID accountId = people.caller(subject).id();
        return unitOfWork.run(() -> {
            consents.lock(accountId);
            final PrivacyChoices before = checkConsents.choices(accountId);
            final List<Purpose> changed =
                    granted ? before.grant(purpose, seenVersion) : before.withdraw(purpose);
            for (final Purpose each : changed) {
                // A withdrawal belongs to the version that had been accepted.
                final int version = granted ? seenVersion : before.latest(each).orElseThrow().policyVersion();
                consents.add(new ConsentEvent(accountId, each, granted, version, origin, accountId,
                        clock.instant()));
            }
            if (!granted && changed.contains(Purpose.PERSONAL_DATA)) {
                holders.forEach(holder -> holder.erase(accountId));
            }
            return checkConsents.choices(accountId);
        });
    }
}
