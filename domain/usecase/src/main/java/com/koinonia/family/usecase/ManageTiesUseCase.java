package com.koinonia.family.usecase;

import com.koinonia.access.Identity;
import com.koinonia.family.model.FamilyException;
import com.koinonia.family.model.Tie;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.model.TieStatus;
import com.koinonia.family.model.gateways.TieRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Who is family of whom. Each tie needs both people, and gives neither of them access to the other. */
public class ManageTiesUseCase {
    private final MeetFamilyUseCase meet;
    private final TieRepository ties;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageTiesUseCase(MeetFamilyUseCase meet, TieRepository ties, Notices notices, UnitOfWork unitOfWork,
                             Clock clock) {
        this.meet = meet;
        this.ties = ties;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Relative> list(String subject) {
        final UUID caller = meet.caller(subject);
        final List<Tie> open = ties.findOpen(caller);
        final Map<UUID, Identity> names = meet.names(caller, open.stream().map(each -> each.other(caller)).toList());
        return open.stream().filter(each -> names.containsKey(each.other(caller)))
                .map(each -> new Relative(each.id(), names.get(each.other(caller)).displayName(),
                        each.kindFor(caller), each.status(), caller.equals(each.from()),
                        each.confirmedAt(), Change.of(each, caller))).toList();
    }

    /** @param kind what the other person is to the caller */
    public void propose(String subject, String code, TieKind kind) {
        final UUID caller = meet.requireReady(subject);
        final UUID other = meet.findByCode(subject, caller, code);
        unitOfWork.run(() -> {
            meet.holdConsents(caller, other);
            if (ties.findOpen(caller).size() >= Tie.MAX_PER_PERSON) {
                throw FamilyException.tooMany(Tie.MAX_PER_PERSON);
            }
            final Tie tie = Tie.propose(caller, other, kind, ties.findBetween(caller, other), clock.instant());
            if (!ties.add(tie)) {
                throw FamilyException.changed();
            }
            notices.send(NoticeKind.FAMILY_ASKED, List.of(other));
            return tie;
        });
    }

    public void answer(String subject, UUID id, boolean accepted) {
        final UUID caller = accepted ? meet.requireReady(subject) : meet.caller(subject);
        final Tie current = find(caller, id);
        save(current, current.answer(caller, accepted, clock.instant()));
    }

    public void end(String subject, UUID id) {
        final UUID caller = meet.caller(subject);
        final Tie current = find(caller, id);
        save(current, current.end(caller, clock.instant()));
    }

    /** @param kind what the other person really is to the caller */
    public void correct(String subject, UUID id, TieKind kind) {
        final UUID caller = meet.requireReady(subject);
        final Tie current = find(caller, id);
        final Tie next = current.correct(caller, kind);
        // It sends a notice, so it counts like any other request.
        meet.count(subject);
        unitOfWork.run(() -> {
            meet.holdConsents(caller, current.other(caller));
            save(current, next);
            notices.send(NoticeKind.FAMILY_ASKED, List.of(current.other(caller)));
            return next;
        });
    }

    public void answerCorrection(String subject, UUID id, boolean accepted) {
        final UUID caller = accepted ? meet.requireReady(subject) : meet.caller(subject);
        final Tie current = find(caller, id);
        save(current, current.answerCorrection(caller, accepted));
    }

    private Tie find(UUID caller, UUID id) {
        return ties.findById(id).filter(each -> each.involves(caller))
                .filter(each -> !meet.names(caller, List.of(each.other(caller))).isEmpty())
                .orElseThrow(FamilyException::notFound);
    }

    private void save(Tie before, Tie after) {
        if (!ties.update(after, before)) {
            throw FamilyException.changed();
        }
    }

    /**
     * @param kind   what that person is to the caller
     * @param sent   the caller proposed it
     * @param since  since when it counts; {@code null} while it waits
     * @param change a correction that waits, or {@code null}
     */
    public record Relative(UUID id, String name, TieKind kind, TieStatus status, boolean sent, Instant since,
                           Change change) {
    }

    /**
     * @param kind what that person would be to the caller
     * @param sent the caller proposed it
     */
    public record Change(TieKind kind, boolean sent) {
        static Change of(Tie tie, UUID caller) {
            return tie.correction() == null ? null
                    : new Change(tie.correctionFor(caller), caller.equals(tie.correction().by()));
        }
    }
}
