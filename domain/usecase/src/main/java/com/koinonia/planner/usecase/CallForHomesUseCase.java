package com.koinonia.planner.usecase;

import com.koinonia.access.Pastors;
import com.koinonia.groups.HomePlanning;
import com.koinonia.planner.model.HomeCall;
import com.koinonia.planner.model.PlannerException;
import com.koinonia.planner.model.gateways.HomeCallRepository;
import com.koinonia.territory.CityPlaces;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** A general invitation to offer a home. It goes to everyone, names nobody and nobody has to answer. */
public class CallForHomesUseCase {
    private static final ZoneId CHURCH = ZoneId.of("America/Bogota");

    private final Pastors pastors;
    private final HomePlanning planning;
    private final CityPlaces places;
    private final HomeCallRepository calls;
    private final Clock clock;

    public CallForHomesUseCase(Pastors pastors, HomePlanning planning, CityPlaces places, HomeCallRepository calls,
                               Clock clock) {
        this.pastors = pastors;
        this.planning = planning;
        this.places = places;
        this.calls = calls;
        this.clock = clock;
    }

    /** For the community. Whoever already offers theirs does not read it. */
    public List<String> read(String subject) {
        return planning.offers(subject) ? List.of() : calls.findOpen(today()).stream().map(HomeCall::area).toList();
    }

    public List<HomeCall> open(String subject) {
        pastors.pastor(subject);
        return calls.findOpen(today());
    }

    public void call(String subject, String area) {
        final Pastors.Pastor pastor = decide(subject);
        calls.save(HomeCall.of(places.named(area).orElseThrow(() ->
                PlannerException.invalid("Elige un barrio de la lista.")), pastor.id(), clock.instant(), today()));
    }

    public void close(String subject, UUID id) {
        decide(subject);
        calls.delete(id);
    }

    public int forgetOld() {
        return calls.deleteBefore(today());
    }

    private Pastors.Pastor decide(String subject) {
        final Pastors.Pastor pastor = pastors.pastor(subject);
        if (!pastor.readsPrivate()) {
            throw PlannerException.onlyPastors();
        }
        return pastor;
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), CHURCH);
    }
}
