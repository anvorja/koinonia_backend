package com.koinonia.talents.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.talents.model.Talent;
import com.koinonia.talents.model.TalentException;
import com.koinonia.talents.model.TalentReview;
import com.koinonia.talents.model.gateways.TalentRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The office looks at the document of who asked for it, and says so. */
public class ReviewTalentsUseCase {
    static final int SHOWN = 200;

    private final People people;
    private final TalentRepository talents;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ReviewTalentsUseCase(People people, TalentRepository talents, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.talents = talents;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Waiting> waiting(String subject) {
        people.recordKeeper(subject);
        final List<Talent> asked = talents.findAsked(SHOWN);
        final Map<UUID, Identity> names = people.findAll(asked.stream().map(Talent::accountId).distinct().toList())
                .stream().collect(Collectors.toMap(Identity::id, Function.identity()));
        return asked.stream().filter(talent -> names.containsKey(talent.accountId()))
                .map(talent -> new Waiting(talent, names.get(talent.accountId()))).toList();
    }

    /** @param note the document that was seen, or why it was not enough */
    public void answer(String subject, UUID id, boolean accepted, String note, int version) {
        final UUID reviewer = people.recordKeeper(subject).id();
        final String clean = Talent.note(note);
        unitOfWork.run(() -> {
            final Talent current = talents.findById(id).orElseThrow(TalentException::notFound);
            if (current.accountId().equals(reviewer)) {
                throw TalentException.ownTalent();
            }
            if (current.version() != version || !talents.update(current.answer(accepted, clean))) {
                throw TalentException.changed();
            }
            talents.record(new TalentReview(id, current.accountId(), accepted, clean, reviewer, clock.instant()));
            return current;
        });
    }

    public record Waiting(Talent talent, Identity owner) {
    }
}
