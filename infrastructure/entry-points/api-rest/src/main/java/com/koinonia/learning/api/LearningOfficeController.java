package com.koinonia.learning.api;

import static com.koinonia.learning.api.LearningController.nameOf;

import com.koinonia.learning.api.LearningController.GuestResponse;
import com.koinonia.learning.model.Area;
import com.koinonia.learning.model.Mentoring;
import com.koinonia.learning.model.Review;
import com.koinonia.learning.usecase.ReviewLearningUseCase;
import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The office reviews what people want to teach. */
@RestController
@RequestMapping("/api/v1/admin/learning")
class LearningOfficeController {
    private final ReviewLearningUseCase review;

    LearningOfficeController(ReviewLearningUseCase review) {
        this.review = review;
    }

    @GetMapping
    ResponseEntity<BoardResponse> board(Principal principal) {
        return LearningController.secret(BoardResponse.of(review.board(principal.getName())));
    }

    @GetMapping("/workshops/{id}/guests")
    ResponseEntity<List<GuestResponse>> guests(Principal principal, @PathVariable UUID id) {
        return LearningController.secret(review.guests(principal.getName(), id).stream().map(GuestResponse::of)
                .toList());
    }

    @PostMapping("/workshops/{id}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decideWorkshop(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        review.decideWorkshop(principal.getName(), id, body.publish(), body.reason(), body.version());
    }

    @PostMapping("/mentors/{accountId}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decideMentor(Principal principal, @PathVariable UUID accountId, @RequestBody DecisionBody body) {
        review.decideMentor(principal.getName(), accountId, body.publish(), body.reason(), body.version());
    }

    @PostMapping("/mentorings/{id}/stop")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void stop(Principal principal, @PathVariable UUID id) {
        review.stopMentoring(principal.getName(), id);
    }

    @PostMapping("/workshops/{id}/removal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeWorkshop(Principal principal, @PathVariable UUID id, @RequestBody RemovalBody body) {
        review.removeWorkshop(principal.getName(), id, body.reason());
    }

    @PostMapping("/mentors/{accountId}/removal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMentor(Principal principal, @PathVariable UUID accountId, @RequestBody RemovalBody body) {
        review.removeMentor(principal.getName(), accountId, body.reason());
    }

    /** @param reason who proposed it reads it */
    record RemovalBody(String reason) {
    }

    /** @param reason only when it is not published */
    record DecisionBody(boolean publish, String reason, int version) {
    }

    record BoardResponse(List<WorkshopRow> workshops, List<MentorRow> mentors, List<MentoringRow> mentorings) {
        static BoardResponse of(ReviewLearningUseCase.Board board) {
            return new BoardResponse(board.workshops().stream().map(each -> new WorkshopRow(each.id(),
                    each.details().title(), each.details().about(), each.details().place(),
                    each.details().startsAt(), each.details().endsAt(), each.details().capacity(),
                    each.details().minors(), nameOf(board.names().get(each.hostId())), each.status(),
                    board.seats().get(each.id()), each.hostId().equals(board.officer()), each.version())).toList(),
                    board.mentors().stream().map(each -> new MentorRow(each.accountId(),
                            nameOf(board.names().get(each.accountId())), each.areas().stream().sorted().toList(),
                            each.about(), each.places(), each.minors(), each.status(),
                            each.accountId().equals(board.officer()), each.version())).toList(),
                    board.mentorings().stream().map(each -> new MentoringRow(each.id(),
                            nameOf(board.names().get(each.mentorId())), nameOf(board.names().get(each.accountId())),
                            each.minorId() != null, each.topic(), each.status(), each.endsOn(),
                            board.paused().contains(each.id()), each.isOf(board.officer()))).toList());
        }
    }

    /** @param own it is of who reads it, so another person decides */
    record WorkshopRow(UUID id, String title, String about, String place, LocalDateTime startsAt,
                       LocalDateTime endsAt, int capacity, boolean minors, String host, Review status, int signedUp,
                       boolean own, int version) {
    }

    record MentorRow(UUID id, String name, List<Area> areas, String about, int places, boolean minors, Review status,
                     boolean own, int version) {
    }

    record MentoringRow(UUID id, String mentor, String person, boolean minor, String topic, Mentoring.Status status,
                        LocalDate endsOn, boolean paused, boolean own) {
    }
}
