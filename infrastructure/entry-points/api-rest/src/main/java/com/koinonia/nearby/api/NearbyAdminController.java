package com.koinonia.nearby.api;

import com.koinonia.nearby.model.Place;
import com.koinonia.nearby.usecase.WatchNeighboursUseCase;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Only for the super administrator, who looks without appearing. */
@RestController
@RequestMapping("/api/v1/admin/nearby")
class NearbyAdminController {
    private final WatchNeighboursUseCase watchNeighbours;

    NearbyAdminController(WatchNeighboursUseCase watchNeighbours) {
        this.watchNeighbours = watchNeighbours;
    }

    @GetMapping
    WatchResponse everyone(Principal principal) {
        final WatchNeighboursUseCase.Watch watch = watchNeighbours.everyone(principal.getName());
        return new WatchResponse(watch.people().stream().map(ShownResponse::of).toList(), watch.more());
    }

    record ShownResponse(UUID accountId, String displayName, String neighborhood, Place point) {
        static ShownResponse of(WatchNeighboursUseCase.Shown shown) {
            return new ShownResponse(shown.member().id(), shown.member().displayName(),
                    shown.member().neighborhood(), shown.point());
        }
    }

    record WatchResponse(List<ShownResponse> people, boolean more) {
    }
}
