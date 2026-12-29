package com.koinonia.market.api;

import com.koinonia.access.Identity;
import com.koinonia.market.model.Ad;
import com.koinonia.market.model.AdDetails;
import com.koinonia.market.model.Application;
import com.koinonia.market.model.Contract;
import com.koinonia.market.usecase.AdsUseCase;
import com.koinonia.market.usecase.ApplyUseCase;
import com.koinonia.market.usecase.KeepMarketUseCase;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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

/** Businesses and jobs, for the community. */
@RestController
@RequestMapping("/api/v1")
class MarketController {
    private final AdsUseCase ads;
    private final ApplyUseCase applying;

    MarketController(AdsUseCase ads, ApplyUseCase applying) {
        this.ads = ads;
        this.applying = applying;
    }

    @GetMapping("/community/market")
    ResponseEntity<MarketResponse> all(Principal principal) {
        final AdsUseCase.Market market = ads.list(principal.getName());
        return secret(new MarketResponse(market.need(), market.office(),
                market.ads().stream().map(each -> AdResponse.of(each.ad(), each.owner())).toList(),
                market.own().stream().map(OwnResponse::of).toList(),
                applying.mine(principal.getName()).stream().map(SentResponse::of).toList()));
    }

    @PostMapping("/me/ads")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void propose(Principal principal, @RequestBody AdBody body) {
        ads.propose(principal.getName(), body.details());
    }

    @PutMapping("/me/ads/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(Principal principal, @PathVariable UUID id, @RequestBody AdBody body) {
        ads.edit(principal.getName(), id, body.details(), body.version());
    }

    @PostMapping("/me/ads/{id}/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        ads.confirm(principal.getName(), id, body.version());
    }

    @PostMapping("/me/ads/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        ads.close(principal.getName(), id, body.version());
    }

    @GetMapping("/me/ads/{id}/applications")
    ResponseEntity<List<ReceivedResponse>> received(Principal principal, @PathVariable UUID id) {
        return secret(applying.received(principal.getName(), id).stream().map(ReceivedResponse::of).toList());
    }

    @PostMapping("/me/received-applications/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        applying.answer(principal.getName(), id, body.chosen(), body.reply());
    }

    @PostMapping("/community/jobs/{id}/applications")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void apply(Principal principal, @PathVariable UUID id, @RequestBody ApplicationBody body) {
        applying.apply(principal.getName(), id, body.message(), body.sharesPhone());
    }

    @DeleteMapping("/me/applications/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal, @PathVariable UUID id) {
        applying.withdraw(principal.getName(), id);
    }

    static <T> ResponseEntity<T> secret(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    static String nameOf(Identity identity) {
        return identity == null || identity.displayName() == null ? "Sin nombre" : identity.displayName();
    }

    /** @param version the one that was read; it is not used in a new one */
    record AdBody(AdDetails.Kind kind, String title, String about, String neighborhood, Boolean paid, String contact,
                  String employer, String schedule, Contract contract, String pay, int version) {
        AdDetails details() {
            return new AdDetails(kind, title, about, neighborhood, paid, contact, employer, schedule, contract, pay);
        }
    }

    record VersionBody(int version) {
    }

    record ApplicationBody(String message, boolean sharesPhone) {
        @Override
        public String toString() {
            return "ApplicationBody[hidden]";
        }
    }

    record AnswerBody(boolean chosen, String reply) {
    }

    /** @param need what to do before publishing or applying; {@code null} when nothing */
    record MarketResponse(KeepMarketUseCase.Need need, boolean office, List<AdResponse> ads, List<OwnResponse> own,
                          List<SentResponse> applications) {
    }

    record AdResponse(UUID id, AdDetails.Kind kind, String title, String about, String neighborhood, Boolean paid,
                      String contact, String employer, String schedule, Contract contract, String pay, String owner,
                      UUID ownerId, LocalDate lastDay) {
        static AdResponse of(Ad ad, Identity owner) {
            final AdDetails details = ad.details();
            return new AdResponse(ad.id(), details.kind(), details.title(), details.about(), details.neighborhood(),
                    details.paid(), details.contact(), details.employer(), details.schedule(), details.contract(),
                    details.pay(), nameOf(owner), ad.ownerId(), ad.lastDay());
        }
    }

    /** @param answer why the office did not publish it, or took it back */
    record OwnResponse(UUID id, AdDetails.Kind kind, String title, String about, String neighborhood, Boolean paid,
                       String contact, String employer, String schedule, Contract contract, String pay,
                       Ad.Status status, String answer, LocalDate lastDay, boolean lapsed, boolean mayConfirm,
                       int applications, int version) {
        static OwnResponse of(AdsUseCase.Own own) {
            final AdDetails details = own.ad().details();
            return new OwnResponse(own.ad().id(), details.kind(), details.title(), details.about(),
                    details.neighborhood(), details.paid(), details.contact(), details.employer(),
                    details.schedule(), details.contract(), details.pay(), own.ad().status(), own.ad().answer(),
                    own.ad().lastDay(), own.lapsed(), own.mayConfirm(), own.applications(), own.ad().version());
        }
    }

    /** @param closed the job is over */
    record SentResponse(UUID id, UUID jobId, String title, String employer, String message, boolean sharesPhone,
                        Application.Status status, String reply, boolean closed, Instant createdAt) {
        static SentResponse of(ApplyUseCase.Sent sent) {
            final Application own = sent.application();
            return new SentResponse(own.id(), own.adId(), sent.job().details().title(),
                    sent.job().details().employer(), own.message(), own.phone(), own.status(), own.reply(),
                    sent.job().status() == Ad.Status.CLOSED, own.createdAt());
        }

        @Override
        public String toString() {
            return "SentResponse[hidden]";
        }
    }

    record ReceivedResponse(UUID id, String name, UUID accountId, String message, String phone,
                            Application.Status status, String reply, Instant createdAt) {
        static ReceivedResponse of(ApplyUseCase.Received received) {
            final Application application = received.application();
            return new ReceivedResponse(application.id(), nameOf(received.person()), application.accountId(),
                    application.message(), received.phone().orElse(null), application.status(), application.reply(),
                    application.createdAt());
        }

        @Override
        public String toString() {
            return "ReceivedResponse[hidden]";
        }
    }
}
