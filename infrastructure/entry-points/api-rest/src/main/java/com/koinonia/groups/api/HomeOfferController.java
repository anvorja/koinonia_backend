package com.koinonia.groups.api;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.koinonia.groups.Rhythm;
import com.koinonia.groups.model.HomeOffer;
import com.koinonia.groups.usecase.EnterGroupsUseCase;
import com.koinonia.groups.usecase.OfferHomeUseCase;
import com.koinonia.groups.usecase.ReviewHomesUseCase;
import java.security.Principal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Homes for meetings: who offers theirs, and the pastors who approve them. */
@RestController
@RequestMapping("/api/v1")
class HomeOfferController {
    private final OfferHomeUseCase offerHome;
    private final ReviewHomesUseCase reviewHomes;

    HomeOfferController(OfferHomeUseCase offerHome, ReviewHomesUseCase reviewHomes) {
        this.offerHome = offerHome;
        this.reviewHomes = reviewHomes;
    }

    @GetMapping("/me/home-offer")
    OwnResponse own(Principal principal) {
        final OfferHomeUseCase.Own own = offerHome.own(principal.getName());
        return new OwnResponse(own.need(), own.area(), own.offer() == null ? null : OfferResponse.of(own.offer()));
    }

    @PutMapping("/me/home-offer")
    OwnResponse offer(Principal principal, @RequestBody OfferBody body) {
        offerHome.offer(principal.getName(), body.terms(), body.othersAgree(), body.version());
        return own(principal);
    }

    @PostMapping("/me/home-offer/pause")
    OwnResponse pause(Principal principal, @RequestBody VersionBody body) {
        offerHome.pause(principal.getName(), true, body.version());
        return own(principal);
    }

    @PostMapping("/me/home-offer/resumption")
    OwnResponse resume(Principal principal, @RequestBody VersionBody body) {
        offerHome.pause(principal.getName(), false, body.version());
        return own(principal);
    }

    @DeleteMapping("/me/home-offer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal) {
        offerHome.withdraw(principal.getName());
    }

    @GetMapping("/admin/home-offers")
    BoardResponse board(Principal principal) {
        final ReviewHomesUseCase.Board board = reviewHomes.board(principal.getName());
        return new BoardResponse(board.decides(), board.offers().stream().map(each -> new OfferedResponse(
                each.offer().id(), each.host().displayName(), each.area(), each.own(),
                OfferResponse.of(each.offer()))).toList());
    }

    @PostMapping("/admin/home-offers/{id}/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        reviewHomes.approve(principal.getName(), id, body.version());
    }

    @PostMapping("/admin/home-offers/{id}/return")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void giveBack(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        reviewHomes.giveBack(principal.getName(), id, body.reason(), body.version());
    }

    record VersionBody(int version) {
    }

    record DecisionBody(String reason, int version) {
    }

    /** @param version {@code null} the first time */
    record OfferBody(HomeOffer.Availability availability, int capacity, Set<DayOfWeek> days,
                     @JsonFormat(pattern = "HH:mm") LocalTime from, @JsonFormat(pattern = "HH:mm") LocalTime until,
                     Rhythm frequency, boolean restWeek, boolean children, boolean parking,
                     HomeOffer.Access access, LocalDate firstDay, LocalDate lastDay, boolean othersAgree,
                     Integer version) {
        HomeOffer.Terms terms() {
            return new HomeOffer.Terms(availability, capacity, days, from, until, frequency, restWeek, children,
                    parking, access, firstDay, lastDay);
        }
    }

    record OwnResponse(EnterGroupsUseCase.Need need, String area, OfferResponse offer) {
    }

    /** @param decides only a pastor approves them */
    record BoardResponse(boolean decides, List<OfferedResponse> offers) {
    }

    record OfferedResponse(UUID id, String host, String area, boolean own, OfferResponse offer) {
    }

    record OfferResponse(HomeOffer.Availability availability, int capacity, List<DayOfWeek> days,
                         @JsonFormat(pattern = "HH:mm") LocalTime from,
                         @JsonFormat(pattern = "HH:mm") LocalTime until, Rhythm frequency,
                         boolean restWeek, boolean children, boolean parking, HomeOffer.Access access,
                         LocalDate firstDay, LocalDate lastDay, HomeOffer.Status status, boolean paused, String note,
                         Instant createdAt, int version) {
        static OfferResponse of(HomeOffer offer) {
            final HomeOffer.Terms terms = offer.terms();
            return new OfferResponse(terms.availability(), terms.capacity(), terms.days().stream().sorted().toList(),
                    terms.from(), terms.until(), terms.frequency(), terms.restWeek(), terms.children(),
                    terms.parking(), terms.access(), terms.firstDay(), terms.lastDay(), offer.status(),
                    offer.paused(), offer.note(), offer.createdAt(), offer.version());
        }
    }
}
