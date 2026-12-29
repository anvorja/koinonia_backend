package com.koinonia.learning.usecase;

import com.koinonia.learning.model.LearningEvent;
import com.koinonia.learning.model.Mentoring;
import com.koinonia.learning.model.Seat;
import com.koinonia.learning.model.Workshop;
import com.koinonia.learning.model.WorkshopDetails;
import com.koinonia.learning.model.gateways.MentorRepository;
import com.koinonia.learning.model.gateways.WorkshopRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.shared.UnitOfWork;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Nothing about people stays longer than what they accepted. */
public class ForgetLearningUseCase implements PersonalDataHolder {
    private static final int MONTHS_KEPT = 6;

    private final KeepLearningUseCase keep;
    private final WorkshopsUseCase joining;
    private final MentorsUseCase guiding;
    private final WorkshopRepository workshops;
    private final MentorRepository mentors;
    private final UnitOfWork unitOfWork;

    public ForgetLearningUseCase(KeepLearningUseCase keep, WorkshopsUseCase joining, MentorsUseCase guiding,
                                 WorkshopRepository workshops, MentorRepository mentors, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.joining = joining;
        this.guiding = guiding;
        this.workshops = workshops;
        this.mentors = mentors;
        this.unitOfWork = unitOfWork;
    }

    @Override
    public void erase(UUID accountId) {
        workshops.findWorkshopsOf(accountId).stream().sorted().forEach(id ->
                workshops.findForChange(id).ifPresent(workshop -> joining.leave(workshop,
                        workshops.findSeats(id).stream().filter(each -> each.accountId().equals(accountId)).toList())));
        workshops.findByHost(accountId).stream().map(Workshop::id).sorted().forEach(id ->
                workshops.findForChange(id).ifPresent(workshop -> {
                    if (workshop.isOpen(keep.now())) {
                        keep.tell(NoticeKind.WORKSHOP_CHANGED,
                                workshops.findSeats(id).stream().map(Seat::accountId).toList(), accountId);
                    }
                    workshops.delete(id);
                }));
        keep.tell(NoticeKind.MENTORING_CHANGED, mentors.findMentoringsOf(accountId).stream()
                .filter(Mentoring::isOpen).map(each -> each.other(accountId)).toList(), accountId);
        mentors.deleteMentoringsOf(accountId);
        mentors.delete(accountId);
    }

    /** Each mentoring lasts what both agreed, and a request without an answer does not wait for ever. */
    public int closeOld() {
        final List<Mentoring> over = mentors.findOpenMentorings().stream()
                .filter(each -> each.isOver(keep.today(), keep.now())).toList();
        over.forEach(each -> unitOfWork.run(() -> {
            guiding.end(each, LearningEvent.Kind.CLOSED, null);
            return each;
        }));
        return over.size();
    }

    /** Only quantities stay. */
    public int forgetOld() {
        final Instant limit = keep.now().atZone(WorkshopDetails.CHURCH).minusMonths(MONTHS_KEPT).toInstant();
        return unitOfWork.run(() -> workshops.forgetBefore(limit) + mentors.forgetBefore(limit));
    }
}
