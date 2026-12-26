package com.koinonia.nearby.api;

import com.koinonia.nearby.model.Closeness;
import com.koinonia.nearby.model.HomePoint;
import com.koinonia.nearby.model.Place;
import com.koinonia.nearby.usecase.FindNeighboursUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Who lives near. The home of a person only goes back to that person. */
@RestController
@RequestMapping("/api/v1")
class NearbyController {
    private final FindNeighboursUseCase findNeighbours;

    NearbyController(FindNeighboursUseCase findNeighbours) {
        this.findNeighbours = findNeighbours;
    }

    @GetMapping("/me/nearby")
    OwnResponse own(Principal principal) {
        final FindNeighboursUseCase.Own own = findNeighbours.own(principal.getName());
        return new OwnResponse(own.need(), own.home().map(HomePoint::home).orElse(null));
    }

    @PutMapping("/me/nearby/home")
    OwnResponse mark(Principal principal, @Valid @RequestBody HomeBody body) {
        findNeighbours.mark(principal.getName(), body.latitude(), body.longitude());
        return own(principal);
    }

    @DeleteMapping("/me/nearby/home")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forget(Principal principal) {
        findNeighbours.forget(principal.getName());
    }

    @GetMapping("/community/nearby")
    SearchResponse search(Principal principal, @RequestParam Closeness within) {
        final FindNeighboursUseCase.Search search = findNeighbours.search(principal.getName(), within);
        return new SearchResponse(search.found().stream().map(NeighbourResponse::of).toList(), search.more());
    }

    record HomeBody(@NotNull(message = "Marca tu casa en el mapa.") Double latitude,
                    @NotNull(message = "Marca tu casa en el mapa.") Double longitude) {
        @Override
        public String toString() {
            return "HomeBody[hidden]";
        }
    }

    /**
     * It does not carry the point that others see. With it, someone could mark false homes until theirs matched the
     * point of another person, and so find the building where that person lives.
     *
     * @param home exact, only for its owner
     */
    record OwnResponse(FindNeighboursUseCase.Need need, Place home) {
    }

    record NeighbourResponse(UUID accountId, String displayName, String neighborhood, Place point,
                             Closeness closeness) {
        static NeighbourResponse of(FindNeighboursUseCase.Neighbour found) {
            return new NeighbourResponse(found.member().id(), found.member().displayName(),
                    found.member().neighborhood(), found.point(), found.closeness());
        }
    }

    record SearchResponse(List<NeighbourResponse> found, boolean more) {
    }
}
