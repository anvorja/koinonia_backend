package com.koinonia.safety.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.safety.model.SafetyException;
import com.koinonia.safety.model.gateways.SafeguardRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Each person decides who stays away from them. The other one is never told. */
public class BlockPeopleUseCase {
    static final int MAX = 200;

    private final People people;
    private final SafeguardRepository safeguards;
    private final Clock clock;

    public BlockPeopleUseCase(People people, SafeguardRepository safeguards, Clock clock) {
        this.people = people;
        this.safeguards = safeguards;
        this.clock = clock;
    }

    public List<Identity> list(String subject) {
        final List<UUID> blocked = safeguards.findBlocked(people.caller(subject).id());
        final Map<UUID, Identity> found = people.findAll(blocked).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
        return blocked.stream().map(found::get).filter(Objects::nonNull).toList();
    }

    public void block(String subject, UUID accountId) {
        final UUID caller = people.caller(subject).id();
        if (caller.equals(accountId)) {
            throw SafetyException.invalid("No puedes bloquear tu propia cuenta.");
        }
        if (people.findAll(List.of(accountId)).isEmpty()) {
            throw SafetyException.personNotFound();
        }
        if (safeguards.findBlocked(caller).size() >= MAX) {
            throw SafetyException.tooManyBlocks();
        }
        safeguards.block(caller, accountId, clock.instant());
    }

    public void unblock(String subject, UUID accountId) {
        safeguards.unblock(people.caller(subject).id(), accountId);
    }
}
