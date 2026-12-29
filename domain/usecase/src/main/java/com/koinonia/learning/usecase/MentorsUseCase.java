package com.koinonia.learning.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Quotas;
import com.koinonia.learning.model.Area;
import com.koinonia.learning.model.LearningEvent;
import com.koinonia.learning.model.LearningException;
import com.koinonia.learning.model.Mentor;
import com.koinonia.learning.model.Mentoring;
import com.koinonia.learning.model.gateways.MentorRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.shared.UnitOfWork;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/** One adult goes with another for a while. For a minor, everything goes through the adult who represents them. */
public class MentorsUseCase {
    private final KeepLearningUseCase keep;
    private final Quotas quotas;
    private final CommunityProfiles profiles;
    private final MentorRepository mentors;
    private final UnitOfWork unitOfWork;

    public MentorsUseCase(KeepLearningUseCase keep, Quotas quotas, CommunityProfiles profiles,
                          MentorRepository mentors, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.quotas = quotas;
        this.profiles = profiles;
        this.mentors = mentors;
        this.unitOfWork = unitOfWork;
    }

    public List<Offered> list(String subject) {
        final UUID caller = keep.community(subject);
        final List<Mentor> seen = mentors.findAll().stream().filter(each -> each.isPublished()
                && !each.accountId().equals(caller) && keep.mayMeet(caller, each.accountId())).toList();
        final Map<UUID, Identity> names = keep.names(seen.stream().map(Mentor::accountId).toList());
        return seen.stream().map(each -> new Offered(each, names.get(each.accountId()), free(each),
                each.minors() && keep.mayTeachMinors(each.accountId()))).toList();
    }

    public Optional<Mentor> own(String subject) {
        return mentors.find(keep.community(subject));
    }

    public List<Own> mentorings(String subject) {
        final UUID caller = keep.community(subject);
        final List<Mentoring> all = mentors.findMentoringsOf(caller).stream()
                .filter(each -> !keep.areApart(each.mentorId(), each.accountId())).toList();
        final Map<UUID, Identity> names = keep.names(all.stream().map(each -> each.other(caller)).toList());
        return all.stream().map(each -> {
            final boolean paused = each.isOpen() && keep.isPaused(each);
            return new Own(each, each.mentorId().equals(caller), names.get(each.other(caller)),
                    keep.minorName(each.accountId(), each.minorId()), paused, !paused && each.showsPhoneTo(caller)
                    ? profiles.phone(each.other(caller)).orElse(null) : null);
        }).toList();
    }

    /** The office reads it again after each change. */
    public void offer(String subject, Set<Area> areas, String about, int places, boolean minors) {
        final UUID caller = keep.ready(subject);
        if (minors && !keep.mayTeachMinors(caller)) {
            throw LearningException.notForMinors();
        }
        quotas.offerService(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            final Mentor next = Mentor.offer(caller, areas, about, places, minors,
                    mentors.findForChange(caller).map(Mentor::version).orElse(0), keep.now());
            KeepLearningUseCase.require(mentors.save(next));
            keep.log(caller, LearningEvent.Kind.PROPOSED, caller);
            keep.tellOffice(caller);
            return next;
        });
    }

    /** Those they already go with stay; those who were waiting for an answer are told. */
    public void withdraw(String subject) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            mentors.findForChange(caller).orElseThrow(LearningException::notFound);
            closeWaiting(caller, caller);
            mentors.delete(caller);
            return caller;
        });
    }

    void closeWaiting(UUID mentor, UUID by) {
        mentors.findMentoringsOf(mentor).stream().filter(each -> each.mentorId().equals(mentor) && each.isOpen()
                && !each.isActive()).forEach(each -> end(each, LearningEvent.Kind.CLOSED, by));
    }

    void end(Mentoring mentoring, LearningEvent.Kind kind, UUID by) {
        KeepLearningUseCase.require(mentors.update(mentoring.end(keep.now())));
        keep.log(mentoring.id(), kind, by);
        keep.tell(NoticeKind.MENTORING_CHANGED, List.of(mentoring.mentorId(), mentoring.accountId()), by);
    }

    public void ask(String subject, UUID mentorId, UUID minorId, Mentoring.Terms terms, boolean phone) {
        final UUID caller = keep.ready(subject);
        requirePhone(caller, phone);
        final Mentoring asked = Mentoring.ask(mentorId, caller, minorId, terms, phone, keep.now());
        quotas.askForContact(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            // The offer is held, so two requests at once are read one after the other.
            final Mentor mentor = mentors.findForChange(mentorId).filter(each -> each.isPublished()
                    && keep.mayMeet(caller, mentorId)).orElseThrow(LearningException::notFound);
            if (minorId != null && !mentor.minors()) {
                throw LearningException.invalid("Esta persona acompaña solo a adultos.");
            }
            requireAllowed(asked);
            final List<Mentoring> open = mentors.findMentoringsOf(caller).stream()
                    .filter(each -> each.accountId().equals(caller) && each.isOpen()).toList();
            if (open.stream().anyMatch(each -> each.mentorId().equals(mentorId)
                    && Objects.equals(each.minorId(), minorId))) {
                throw LearningException.already("Ya le pediste mentoría a esta persona. Mira «Mis mentorías».");
            }
            if (open.stream().filter(each -> !each.isActive()).count() >= Mentoring.MAX_ASKED) {
                throw LearningException.full("Ya tienes " + Mentoring.MAX_ASKED + " solicitudes sin responder.");
            }
            requireRoom(mentor);
            mentors.add(asked);
            keep.log(asked.id(), LearningEvent.Kind.ASKED, caller);
            keep.tell(NoticeKind.MENTORING_ASKED, List.of(mentorId), caller);
            return asked;
        });
    }

    /** The mentor accepts or proposes other terms; who asked accepts what the mentor proposed. */
    public void answer(String subject, UUID id, Mentoring.Terms terms, boolean phone, int version) {
        final UUID caller = keep.ready(subject);
        requirePhone(caller, phone);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            final Mentoring current = find(caller, id);
            final Mentor mentor = mentors.findForChange(current.mentorId()).filter(Mentor::isPublished)
                    .orElseThrow(() -> LearningException.notReady(
                            "Espera a que la oficina publique otra vez este ofrecimiento."));
            requireAllowed(current);
            requireRoom(mentor);
            final Mentoring next = current.answer(caller, terms, phone, version, keep.today());
            KeepLearningUseCase.require(mentors.update(next));
            keep.log(id, next.isActive() ? LearningEvent.Kind.AGREED : LearningEvent.Kind.ANSWERED, caller);
            keep.tell(NoticeKind.MENTORING_CHANGED, List.of(next.other(caller)), caller);
            return next;
        });
    }

    /** Nobody needs permission to stop, so it asks for nothing else. */
    public void close(String subject, UUID id, int version) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Mentoring next = mentors.findMentoring(id).orElseThrow(LearningException::notFound)
                    .close(caller, version, keep.now());
            KeepLearningUseCase.require(mentors.update(next));
            keep.log(id, LearningEvent.Kind.CLOSED, caller);
            keep.tell(NoticeKind.MENTORING_CHANGED, List.of(next.other(caller)), caller);
            return next;
        });
    }

    private Mentoring find(UUID caller, UUID id) {
        return mentors.findMentoring(id).filter(each -> each.isOf(caller)
                && keep.mayMeet(caller, each.other(caller))).orElseThrow(LearningException::notFound);
    }

    private void requireAllowed(Mentoring mentoring) {
        if (mentoring.minorId() != null) {
            keep.requireForMinors(mentoring.mentorId());
            if (!keep.represents(mentoring.accountId(), mentoring.minorId())) {
                throw LearningException.notFound();
            }
        }
    }

    private void requireRoom(Mentor mentor) {
        if (free(mentor) == 0) {
            throw LearningException.full("Por ahora esta persona no puede acompañar a alguien más.");
        }
    }

    private int free(Mentor mentor) {
        return Math.max(0, mentor.places() - (int) mentors.findMentoringsOf(mentor.accountId()).stream()
                .filter(each -> each.isActive() && each.mentorId().equals(mentor.accountId())).count());
    }

    private void requirePhone(UUID caller, boolean shares) {
        if (shares && profiles.phone(caller).isEmpty()) {
            throw LearningException.notReady("Primero escribe tu teléfono en «Tus datos».");
        }
    }

    static Stream<UUID> both(Mentoring mentoring) {
        return Stream.of(mentoring.mentorId(), mentoring.accountId());
    }

    /** @param minors may go with minors today */
    public record Offered(Mentor mentor, Identity person, int free, boolean minors) {
    }

    /**
     * @param guiding   the caller is the mentor
     * @param minorName who it is for, when it is not the adult
     * @param paused    they may not go on for now
     * @param phone     only while it lasts, and if the other person shares it
     */
    public record Own(Mentoring mentoring, boolean guiding, Identity other, String minorName, boolean paused,
                      String phone) {
    }
}
