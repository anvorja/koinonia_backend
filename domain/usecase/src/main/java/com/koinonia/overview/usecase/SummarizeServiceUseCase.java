package com.koinonia.overview.usecase;

import com.koinonia.access.People;
import com.koinonia.groups.GroupDemand;
import com.koinonia.newcomers.NewcomerFigures;
import com.koinonia.shared.SmallCells;
import com.koinonia.trips.TripFigures;
import com.koinonia.volunteers.ServiceFigures;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** How the community serves today, in figures. It names nobody, and who keeps the records reads it. */
public class SummarizeServiceUseCase {
    private final People people;
    private final GroupDemand groups;
    private final ServiceFigures services;
    private final TripFigures trips;
    private final NewcomerFigures newcomers;
    private final Clock clock;

    public SummarizeServiceUseCase(People people, GroupDemand groups, ServiceFigures services, TripFigures trips,
                                   NewcomerFigures newcomers, Clock clock) {
        this.people = people;
        this.groups = groups;
        this.services = services;
        this.trips = trips;
        this.newcomers = newcomers;
        this.clock = clock;
    }

    public Summary summary(String subject) {
        people.recordKeeper(subject);
        final List<GroupDemand.Open> open = groups.open();
        final ServiceFigures.Count service = services.open();
        final TripFigures.Count trip = trips.upcoming();
        return new Summary(clock.instant(),
                new Groups(open.size(), open.stream().mapToInt(GroupDemand.Open::free).sum(),
                        (int) open.stream().filter(each -> each.free() == 0).count()),
                new Services(service.services(), service.free(), service.empty(), SmallCells.hide(service.asked())),
                new Trips(trip.trips(), trip.free(), SmallCells.hide(trip.asked())), Newcomers.of(newcomers.today()));
    }

    public record Summary(Instant at, Groups groups, Services services, Trips trips, Newcomers newcomers) {
    }

    /** @param full those without a free place */
    public record Groups(int open, int free, int full) {
    }

    /** @param asked {@code null} when they are so few that someone could tell who they are */
    public record Services(int open, int free, int empty, Integer asked) {
    }

    /** @param asked {@code null} when they are so few that someone could tell who they are */
    public record Trips(int open, int free, Integer asked) {
    }

    /**
     * What is {@code null} is about too few people: the secretary does not know who accompanies each one.
     *
     * @param waiting exact, because whoever keeps the records already reads who they are
     */
    public record Newcomers(int days, Integer arrived, int waiting, Integer silent, Integer talked,
                            Map<String, Integer> interests) {
        static Newcomers of(NewcomerFigures.Count count) {
            return new Newcomers(count.days(), SmallCells.hide(count.arrived()), count.waiting(),
                    SmallCells.hide(count.silent()), SmallCells.hide(count.talked()),
                    SmallCells.hideEach(count.interests()));
        }
    }
}
