package com.koinonia.learning.api;

import com.koinonia.access.Identity;
import com.koinonia.learning.model.Area;
import com.koinonia.learning.model.Mentor;
import com.koinonia.learning.model.Mentoring;
import com.koinonia.learning.model.Review;
import com.koinonia.learning.model.WorkshopDetails;
import com.koinonia.learning.usecase.KeepLearningUseCase;
import com.koinonia.learning.usecase.MentorsUseCase;
import com.koinonia.learning.usecase.StartLearningUseCase;
import com.koinonia.learning.usecase.WorkshopsUseCase;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Workshops and mentoring, for the community. */
@RestController
@RequestMapping("/api/v1")
class LearningController {
    private final StartLearningUseCase start;
    private final WorkshopsUseCase workshops;
    private final MentorsUseCase mentors;

    LearningController(StartLearningUseCase start, WorkshopsUseCase workshops, MentorsUseCase mentors) {
        this.start = start;
        this.workshops = workshops;
        this.mentors = mentors;
    }

    @GetMapping("/community/learning")
    ResponseEntity<LearningResponse> all(Principal principal) {
        final String subject = principal.getName();
        final StartLearningUseCase.Start own = start.start(subject);
        return secret(new LearningResponse(own.need(), own.office(), own.mayTeachMinors(),
                own.wards().stream().map(each -> new WardResponse(each.id(), each.firstName())).toList(),
                workshops.list(subject).stream().map(WorkshopResponse::of).toList(),
                mentors.list(subject).stream().map(MentorResponse::of).toList(),
                mentors.own(subject).map(OwnOffer::of).orElse(null),
                mentors.mentorings(subject).stream().map(MentoringResponse::of).toList()));
    }

    @PostMapping("/me/workshops")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void propose(Principal principal, @RequestBody WorkshopBody body) {
        workshops.propose(principal.getName(), body.details());
    }

    @PutMapping("/me/workshops/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(Principal principal, @PathVariable UUID id, @RequestBody WorkshopBody body) {
        workshops.edit(principal.getName(), id, body.details(), body.version());
    }

    @PostMapping("/me/workshops/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(Principal principal, @PathVariable UUID id, @RequestBody CancelBody body) {
        workshops.cancel(principal.getName(), id, body.reason(), body.version());
    }

    @GetMapping("/me/workshops/{id}/guests")
    ResponseEntity<List<GuestResponse>> guests(Principal principal, @PathVariable UUID id) {
        return secret(workshops.guests(principal.getName(), id).stream().map(GuestResponse::of).toList());
    }

    @PostMapping("/me/workshops/{id}/seats")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void signUp(Principal principal, @PathVariable UUID id, @RequestBody SeatBody body) {
        workshops.signUp(principal.getName(), id, body.minorId());
    }

    @DeleteMapping("/me/workshops/{id}/seats/{seatId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(Principal principal, @PathVariable UUID id, @PathVariable UUID seatId) {
        workshops.leave(principal.getName(), id, seatId);
    }

    @PutMapping("/me/mentor")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void offer(Principal principal, @RequestBody MentorBody body) {
        mentors.offer(principal.getName(), body.areas(), body.about(), body.places(), body.minors());
    }

    @DeleteMapping("/me/mentor")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal) {
        mentors.withdraw(principal.getName());
    }

    @PostMapping("/community/mentors/{accountId}/requests")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ask(Principal principal, @PathVariable UUID accountId, @RequestBody AskBody body) {
        mentors.ask(principal.getName(), accountId, body.minorId(), new Mentoring.Terms(body.topic(), body.weeks()),
                body.sharesPhone());
    }

    @PostMapping("/me/mentorings/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        mentors.answer(principal.getName(), id, new Mentoring.Terms(body.topic(), body.weeks()), body.sharesPhone(),
                body.version());
    }

    @PostMapping("/me/mentorings/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        mentors.close(principal.getName(), id, body.version());
    }

    static <T> ResponseEntity<T> secret(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    static String nameOf(Identity identity) {
        return identity == null || identity.displayName() == null ? "Sin nombre" : identity.displayName();
    }

    /** @param version the one that was read; it is not used in a new one */
    record WorkshopBody(String title, String about, String place, LocalDateTime startsAt, LocalDateTime endsAt,
                        int capacity, boolean minors, int version) {
        WorkshopDetails details() {
            return new WorkshopDetails(title, about, place, startsAt, endsAt, capacity, minors);
        }
    }

    record CancelBody(String reason, int version) {
    }

    record VersionBody(int version) {
    }

    record SeatBody(UUID minorId) {
    }

    record MentorBody(Set<Area> areas, String about, int places, boolean minors) {
    }

    record AskBody(UUID minorId, String topic, int weeks, boolean sharesPhone) {
    }

    record AnswerBody(String topic, int weeks, boolean sharesPhone, int version) {
    }

    /** @param need what to do before taking part; {@code null} when nothing */
    record LearningResponse(KeepLearningUseCase.Need need, boolean office, boolean mayTeachMinors,
                            List<WardResponse> minors, List<WorkshopResponse> workshops,
                            List<MentorResponse> mentors, OwnOffer offer, List<MentoringResponse> mentorings) {
    }

    record WardResponse(UUID id, String name) {
    }

    /**
     * @param minorsNow minors may sign up today
     * @param version   only for who teaches it, like {@code minors}
     */
    record WorkshopResponse(UUID id, String title, String about, String place, LocalDateTime startsAt,
                            LocalDateTime endsAt, int capacity, String host, UUID hostId, boolean mine, boolean open,
                            int free, int waiting, boolean minors, boolean minorsNow, Review status, String answer,
                            int version, List<SeatResponse> seats) {
        static WorkshopResponse of(WorkshopsUseCase.Shown shown) {
            final WorkshopDetails details = shown.workshop().details();
            return new WorkshopResponse(shown.workshop().id(), details.title(), details.about(), details.place(),
                    details.startsAt(), details.endsAt(), details.capacity(), nameOf(shown.host()),
                    shown.workshop().hostId(), shown.mine(), shown.open(), shown.free(), shown.waiting(),
                    details.minors(), shown.minors(), shown.workshop().status(), shown.workshop().answer(),
                    shown.workshop().version(), shown.own().stream().map(SeatResponse::of).toList());
        }
    }

    /** @param waiting position among those who wait; 0 when they have a place */
    record SeatResponse(UUID id, UUID minorId, String minorName, int waiting) {
        static SeatResponse of(WorkshopsUseCase.Place place) {
            return new SeatResponse(place.seat().id(), place.seat().minorId(), place.minorName(), place.waiting());
        }
    }

    /** @param adult who signed up, and who to talk with when a minor comes */
    record GuestResponse(UUID id, String adult, boolean minor, String minorName, boolean waiting) {
        static GuestResponse of(WorkshopsUseCase.Guest guest) {
            return new GuestResponse(guest.seat().id(), nameOf(guest.adult()), guest.seat().minorId() != null,
                    guest.minorName(), guest.waiting());
        }
    }

    record MentorResponse(UUID id, String name, List<Area> areas, String about, int free, boolean minors) {
        static MentorResponse of(MentorsUseCase.Offered offered) {
            return new MentorResponse(offered.mentor().accountId(), nameOf(offered.person()),
                    offered.mentor().areas().stream().sorted().toList(), offered.mentor().about(), offered.free(),
                    offered.minors());
        }
    }

    record OwnOffer(List<Area> areas, String about, int places, boolean minors, Review status, String answer) {
        static OwnOffer of(Mentor mentor) {
            return new OwnOffer(mentor.areas().stream().sorted().toList(), mentor.about(), mentor.places(),
                    mentor.minors(), mentor.status(), mentor.answer());
        }
    }

    record MentoringResponse(UUID id, boolean guiding, String other, UUID otherId, boolean minor, String minorName,
                             String topic, int weeks, Mentoring.Status status, LocalDate endsOn, Instant createdAt,
                             boolean paused, String phone, int version) {
        static MentoringResponse of(MentorsUseCase.Own own) {
            final Mentoring mentoring = own.mentoring();
            return new MentoringResponse(mentoring.id(), own.guiding(), nameOf(own.other()),
                    own.guiding() ? mentoring.accountId() : mentoring.mentorId(), mentoring.minorId() != null,
                    own.minorName(), mentoring.topic(), mentoring.weeks(), mentoring.status(), mentoring.endsOn(),
                    mentoring.createdAt(), own.paused(), own.phone(), mentoring.version());
        }

        @Override
        public String toString() {
            return "MentoringResponse[hidden]";
        }
    }
}
