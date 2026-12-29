package com.koinonia.learning.usecase;

import com.koinonia.access.Identity;
import com.koinonia.learning.model.LearningEvent;
import com.koinonia.learning.model.LearningException;
import com.koinonia.learning.model.Mentor;
import com.koinonia.learning.model.Mentoring;
import com.koinonia.learning.model.Review;
import com.koinonia.learning.model.Workshop;
import com.koinonia.learning.model.gateways.MentorRepository;
import com.koinonia.learning.model.gateways.WorkshopRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The office reads what people propose before the community does, and may stop it at any moment. */
public class ReviewLearningUseCase {
    private final KeepLearningUseCase keep;
    private final WorkshopsUseCase joining;
    private final MentorsUseCase guiding;
    private final WorkshopRepository workshops;
    private final MentorRepository mentors;
    private final UnitOfWork unitOfWork;

    public ReviewLearningUseCase(KeepLearningUseCase keep, WorkshopsUseCase joining, MentorsUseCase guiding,
                                 WorkshopRepository workshops, MentorRepository mentors, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.joining = joining;
        this.guiding = guiding;
        this.workshops = workshops;
        this.mentors = mentors;
        this.unitOfWork = unitOfWork;
    }

    public Board board(String subject) {
        final UUID officer = keep.officer(subject);
        final List<Workshop> current = workshops.findCurrent(keep.now());
        final List<Mentor> offers = mentors.findAll().stream().filter(each -> each.status() != Review.REJECTED)
                .toList();
        final List<Mentoring> open = mentors.findOpenMentorings();
        return new Board(officer, current, current.stream().collect(Collectors.toMap(Workshop::id,
                each -> workshops.findSeats(each.id()).size())), offers, open,
                open.stream().filter(keep::isPaused).map(Mentoring::id).toList(),
                keep.names(Stream.of(current.stream().map(Workshop::hostId),
                        offers.stream().map(Mentor::accountId), open.stream().flatMap(MentorsUseCase::both))
                        .flatMap(Function.identity()).toList()));
    }

    /** @param reason why not; taking back what was published also needs one */
    public void decideWorkshop(String subject, UUID id, boolean publish, String reason, int version) {
        keep.officer(subject);
        unitOfWork.run(() -> {
            final Workshop current = workshops.findForChange(id).orElseThrow(LearningException::notFound);
            final UUID officer = keep.officerFor(subject, current.hostId());
            if (publish) {
                if (current.details().minors()) {
                    keep.requireForMinors(current.hostId());
                }
                decided(current.publish(version, keep.now()), LearningEvent.Kind.PUBLISHED, officer);
            } else if (current.status() == Review.PUBLISHED) {
                joining.cancelled(current.cancel(reason, version, keep.now()), officer);
            } else {
                decided(current.reject(reason, version), LearningEvent.Kind.REJECTED, officer);
            }
            keep.tell(NoticeKind.LEARNING_ANSWERED, List.of(current.hostId()), officer);
            return current;
        });
    }

    public List<WorkshopsUseCase.Guest> guests(String subject, UUID id) {
        final UUID officer = keep.officer(subject);
        return joining.guests(workshops.find(id).orElseThrow(LearningException::notFound), officer);
    }

    public void decideMentor(String subject, UUID accountId, boolean publish, String reason, int version) {
        final UUID officer = keep.officerFor(subject, accountId);
        unitOfWork.run(() -> {
            final Mentor current = mentors.findForChange(accountId).orElseThrow(LearningException::notFound);
            if (publish && current.minors()) {
                keep.requireForMinors(accountId);
            }
            KeepLearningUseCase.require(mentors.save(publish ? current.publish(version)
                    : current.reject(reason, version)));
            if (!publish) {
                guiding.closeWaiting(accountId, officer);
            }
            keep.log(accountId, publish ? LearningEvent.Kind.PUBLISHED : LearningEvent.Kind.REJECTED, officer);
            keep.tell(NoticeKind.LEARNING_ANSWERED, List.of(accountId), officer);
            return current;
        });
    }

    public void stopMentoring(String subject, UUID id) {
        keep.officer(subject);
        unitOfWork.run(() -> {
            final Mentoring current = mentors.findMentoring(id).orElseThrow(LearningException::notFound);
            guiding.end(current, LearningEvent.Kind.STOPPED,
                    keep.officerFor(subject, current.mentorId(), current.accountId()));
            return current;
        });
    }

    private void decided(Workshop next, LearningEvent.Kind kind, UUID officer) {
        KeepLearningUseCase.require(workshops.update(next));
        keep.log(next.id(), kind, officer);
    }

    /**
     * @param officer who reads it: they do not decide about what is theirs
     * @param seats   how many signed up to each workshop
     * @param paused  mentorings that may not go on for now
     */
    public record Board(UUID officer, List<Workshop> workshops, Map<UUID, Integer> seats, List<Mentor> mentors,
                        List<Mentoring> mentorings, List<UUID> paused, Map<UUID, Identity> names) {
    }
}
