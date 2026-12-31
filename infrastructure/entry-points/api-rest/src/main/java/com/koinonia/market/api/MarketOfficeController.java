package com.koinonia.market.api;

import com.koinonia.market.api.MarketController.AdResponse;
import com.koinonia.market.model.Ad;
import com.koinonia.market.usecase.ReviewMarketUseCase;
import java.security.Principal;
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

/** The office reviews the ads. */
@RestController
@RequestMapping("/api/v1/admin/market")
class MarketOfficeController {
    private final ReviewMarketUseCase review;

    MarketOfficeController(ReviewMarketUseCase review) {
        this.review = review;
    }

    @GetMapping
    ResponseEntity<List<AdRow>> board(Principal principal) {
        final ReviewMarketUseCase.Board board = review.board(principal.getName());
        return MarketController.secret(board.ads().stream().map(each -> new AdRow(
                AdResponse.of(each, board.names().get(each.ownerId())), each.status(),
                board.applications().getOrDefault(each.id(), 0), each.ownerId().equals(board.officer()),
                each.version())).toList());
    }

    @PostMapping("/ads/{id}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        review.decide(principal.getName(), id, body.publish(), body.reason(), body.version());
    }

    @PostMapping("/ads/{id}/removal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(Principal principal, @PathVariable UUID id, @RequestBody RemovalBody body) {
        review.remove(principal.getName(), id, body.reason());
    }

    /** @param reason the owner reads it */
    record RemovalBody(String reason) {
    }

    /** @param reason only when it is not published */
    record DecisionBody(boolean publish, String reason, int version) {
    }

    /**
     * @param applications how many; the office does not read them
     * @param own          it is of who reads it, so another person decides
     */
    record AdRow(AdResponse ad, Ad.Status status, int applications, boolean own, int version) {
    }
}
