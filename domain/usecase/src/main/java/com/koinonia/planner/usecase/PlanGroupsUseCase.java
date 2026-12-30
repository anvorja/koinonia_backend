package com.koinonia.planner.usecase;

import com.koinonia.access.Pastors;
import com.koinonia.family.Households;
import com.koinonia.groups.HomePlanning;
import com.koinonia.groups.NearSeekers;
import com.koinonia.nearby.HomePlaces;
import com.koinonia.planner.model.Party;
import com.koinonia.planner.model.Plan;
import com.koinonia.planner.model.Planner;
import com.koinonia.planner.model.PlannerException;
import com.koinonia.planner.model.PlannerSettings;
import com.koinonia.planner.model.Preference;
import com.koinonia.planner.model.Seeker;
import com.koinonia.planner.model.Spot;
import com.koinonia.planner.model.Streets;
import com.koinonia.planner.model.Venue;
import com.koinonia.planner.model.Zones;
import com.koinonia.planner.model.gateways.PlannerSettingsRepository;
import com.koinonia.shared.Headcount;
import com.koinonia.territory.CityPlaces;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Where people who wait could meet. Who plans chooses a goal, never an algorithm, and reads quantities, never names. It
 * proposes: a pastor decides, and who lives in the home always answers first.
 */
public class PlanGroupsUseCase {
    private static final int OPTIONS = 3;
    private static final int ENOUGH = 3;
    /** A group of people is not a zone when the closest ones are farther than this from each other. */
    private static final double GAP = 1500;
    private static final int ROUND = 100;
    /** Of someone who walks calmly. */
    private static final double METERS_A_MINUTE = 75;
    /** Twenty minutes. */
    private static final double WALK = 20 * METERS_A_MINUTE;
    private static final int[] STEPS = {500, 1000, 1500, 2000, 3000, 5000, 10_000, 15_000};

    private final Pastors pastors;
    private final HomePlanning planning;
    private final CityPlaces places;
    private final Households households;
    private final PlannerSettingsRepository settings;
    private final NearSeekers near;
    private final Streets streets;

    public PlanGroupsUseCase(Pastors pastors, HomePlanning planning, CityPlaces places, Households households,
                             PlannerSettingsRepository settings, NearSeekers near, Streets streets) {
        this.pastors = pastors;
        this.planning = planning;
        this.places = places;
        this.households = households;
        this.settings = settings;
        this.near = near;
        this.streets = streets;
    }

    public Result plan(String subject, Goal goal, HomePlanning.Slot slot) {
        final boolean decides = pastors.pastor(subject).readsPrivate();
        if (goal == null || slot.day() == null || slot.time() == null || slot.rhythm() == null) {
            throw PlannerException.invalid("Elige qué quieres lograr, el día, la hora y cada cuánto se reunirían.");
        }
        final Scene scene = new Scene(slot, settings.find());
        return switch (goal) {
            case NEW_GROUP -> scene.result(decides, scene.oneHome(), List.of(), 0);
            case SPREAD -> scene.spread(decides);
            case GAPS -> scene.gaps(decides);
        };
    }

    /** The home is asked first. Nobody who waits is told until a pastor approves the group. */
    public void prepare(String subject, UUID offerId, HomePlanning.Slot slot, String name, String leaderCode) {
        decide(subject);
        if (slot.day() == null || slot.time() == null || slot.rhythm() == null) {
            throw PlannerException.changed();
        }
        planning.prepare(offerId, slot, name, leaderCode, settings.find().most());
    }

    /** @return how many people heard about a group that already goes on, hidden when they are few */
    public Headcount tell(String subject, UUID groupId) {
        decide(subject);
        final HomePlanning.Going group = planning.going().stream().filter(each -> each.id().equals(groupId))
                .findFirst().orElseThrow(PlannerException::notFound);
        return Headcount.of(planning.tell(near.of(group.hostId(), group.stepFree()), groupId));
    }

    private void decide(String subject) {
        if (!pastors.pastor(subject).readsPrivate()) {
            throw PlannerException.onlyPastors();
        }
    }

    static Map<UUID, Spot> spots(CityPlaces places, Collection<UUID> accounts) {
        return places.of(accounts).entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                each -> spot(each.getValue())));
    }

    private static Spot spot(HomePlaces.Point point) {
        return new Spot(point.latitude(), point.longitude());
    }

    /** What there is today for that day and hour. It is gone with the answer. */
    private final class Scene {
        private final HomePlanning.Slot slot;
        private final PlannerSettings limits;
        private final HomePlanning.Homes homes;
        private final Map<UUID, HomePlanning.Home> offered;
        private final Map<UUID, HomePlanning.Going> going;
        private final Map<UUID, Spot> spots;
        private final List<Party> parties;
        private final List<Venue> fresh;
        private final List<Venue> all;
        private final Map<Spot, ToDoubleFunction<Spot>> known = new HashMap<>();
        private final int unplaced;

        private Scene(HomePlanning.Slot slot, PlannerSettings limits) {
            this.slot = slot;
            this.limits = limits;
            this.homes = planning.homes(slot);
            this.offered = homes.fit().stream()
                    .collect(Collectors.toMap(HomePlanning.Home::offerId, Function.identity()));
            this.going = planning.going().stream()
                    .collect(Collectors.toMap(HomePlanning.Going::id, Function.identity()));
            final Map<UUID, HomePlanning.Needs> waiting = planning.seekers();
            final Set<UUID> everyone = new HashSet<>(waiting.keySet());
            homes.fit().forEach(each -> everyone.add(each.hostId()));
            going.values().forEach(each -> everyone.add(each.hostId()));
            everyone.addAll(homes.others());
            this.spots = PlanGroupsUseCase.spots(places, everyone);
            this.parties = parties(waiting);
            this.unplaced = (int) waiting.keySet().stream().filter(each -> !spots.containsKey(each)).count();
            this.fresh = homes.fit().stream().filter(each -> spots.containsKey(each.hostId()))
                    .filter(each -> each.capacity() >= limits.least())
                    .map(each -> new Venue(each.offerId(), spots.get(each.hostId()),
                            Math.min(each.capacity(), limits.most()), each.stepFree(), false, each.groups())).toList();
            this.all = Stream.concat(fresh.stream(), going.values().stream()
                    .filter(each -> spots.containsKey(each.hostId())).map(each -> new Venue(each.id(),
                            spots.get(each.hostId()), each.free(), each.stepFree(), true, 1))).toList();
        }

        /** Each home is measured once, for every goal. */
        private ToDoubleFunction<Spot> way(Spot home, double farthest) {
            return known.computeIfAbsent(home, each -> streets.to(each, farthest));
        }

        private List<Party> parties(Map<UUID, HomePlanning.Needs> waiting) {
            final Map<UUID, UUID> homeOf = households.of(waiting.keySet());
            return waiting.entrySet().stream().filter(each -> spots.containsKey(each.getKey()))
                    .map(each -> new Seeker(each.getKey(), spots.get(each.getKey()), each.getValue().near(),
                            each.getValue().stepFree()))
                    .sorted(Comparator.comparing(Seeker::id))
                    .collect(Collectors.groupingBy(each -> homeOf.getOrDefault(each.id(), each.id()))).values()
                    .stream().map(Party::new).toList();
        }

        /** The homes that would help most, each one alone. */
        private List<Option> oneHome() {
            final Planner planner = new Planner(parties, fresh, limits, Preference.CLOSE, this::way);
            final List<Plan> best = fresh.stream().map(planner::with).filter(each -> each.seated() > 0)
                    // Bringing one more person is worth half of the longest way.
                    .sorted(Comparator.comparingDouble((Plan each) -> each.cost()
                            - each.seated() * limits.reach() / 2.0)).limit(OPTIONS).toList();
            return IntStream.range(0, best.size()).mapToObj(each -> option(best.get(each), each == 0
                    ? "La que más ayuda" : each == 1 ? "Otra buena opción" : "Una tercera opción")).toList();
        }

        private Result spread(boolean decides) {
            final Map<String, Preference> wanted = Map.of("Menos camino para la gente", Preference.CLOSE,
                    "Con menos casas", Preference.FEW, "Grupos parejos y casas que descansan", Preference.EVEN);
            final Map<String, Plan> plans = wanted.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                    each -> new Planner(parties, all, limits, each.getValue(), this::way).spread()));
            final List<Option> options = new ArrayList<>();
            final Set<Object> seen = new HashSet<>();
            for (final String title : List.of("Menos camino para la gente", "Con menos casas",
                    "Grupos parejos y casas que descansan")) {
                final Plan plan = plans.get(title);
                if (plan.seated() > 0 && seen.add(plan.opened())) {
                    options.add(option(plan, title));
                }
            }
            final List<Seeker> left = people(plans.get("Menos camino para la gente"));
            final List<Zone> zones = zones(left);
            return result(decides, options, zones, left.size());
        }

        private Result gaps(boolean decides) {
            final List<Seeker> left = people(new Planner(parties, all, limits, Preference.CLOSE,
                    this::way).spread());
            return result(decides, List.of(), zones(left), left.size());
        }

        private static List<Seeker> people(Plan plan) {
            return plan.left().stream().flatMap(each -> each.people().stream()).toList();
        }

        private Result result(boolean decides, List<Option> options, List<Zone> zones, int left) {
            final int inZones = zones.stream().mapToInt(Zone::people).sum();
            final int located = parties.stream().mapToInt(each -> each.people().size()).sum();
            return new Result(decides, Headcount.total(List.of(located, unplaced)), Headcount.of(unplaced),
                    homes.offered(), homes.fit().size(),
                    // Only when that day falls short: another one may work better.
                    homes.fit().size() < ENOUGH ? other() : List.of(), options, zones,
                    Headcount.of(left - inZones));
        }

        private List<HomePlanning.Fit> other() {
            return planning.alternatives(slot.time()).stream().filter(each -> each.homes() > homes.fit().size())
                    // One for each day, so there is something to choose.
                    .collect(Collectors.toMap(HomePlanning.Fit::day, Function.identity(), (more, less) -> more,
                            LinkedHashMap::new)).values().stream().limit(OPTIONS).toList();
        }

        private Option option(Plan plan, String title) {
            final List<Chosen> chosen = plan.seats().keySet().stream().filter(each -> !each.going())
                    .map(each -> chosen(plan, each)).sorted(Comparator.comparingInt(Chosen::people).reversed()
                            .thenComparing(each -> each.offerId())).toList();
            final List<Joined> joined = plan.seats().keySet().stream().filter(Venue::going)
                    .map(each -> new Joined(each.id(), going.get(each.id()).name(), Headcount.of(plan.people(each))))
                    .sorted(Comparator.comparing(Joined::name)).toList();
            final List<Integer> counts = Stream.concat(chosen.stream().map(Chosen::people), plan.seats().keySet()
                    .stream().filter(Venue::going).map(plan::people)).toList();
            return new Option(title, Headcount.total(counts), Headcount.of(plan.pending()), round(plan.average()),
                    chosen, joined);
        }

        private Chosen chosen(Plan plan, Venue venue) {
            final HomePlanning.Home home = offered.get(venue.id());
            final int people = plan.people(venue);
            final int average = round(plan.average(venue));
            final int within = within(plan.farthest(venue));
            final List<String> why = new ArrayList<>();
            why.add("Pueden llegar " + people + " personas, a unos " + distance(average)
                    + " en promedio por las calles (" + minutes(average) + " a pie). Nadie queda a más de "
                    + distance(within) + ".");
            why.add(onFoot(people, plan.beyond(venue, WALK)));
            why.add("Tiene lugar para " + venue.room() + ", sin contar a quien lidera ni a quien recibe.");
            why.add(home.groups() == 0 ? "No recibe otro grupo."
                    : "Ya recibe " + (home.groups() == 1 ? "otro grupo" : home.groups() + " grupos")
                    + ": piensa si conviene que descanse.");
            if (home.stepFree()) {
                why.add("Se entra sin escaleras o hay ascensor.");
            }
            why.add((home.children() ? "Recibe niños" : "No recibe niños")
                    + (home.parking() ? " y hay parqueadero." : " y no hay parqueadero."));
            if (home.askFirst()) {
                why.add("Antes de proponerle algo, habla con esa persona: así lo pidió.");
            }
            return new Chosen(venue.id(), home.host(), places.nameAt(venue.spot().latitude(),
                    venue.spot().longitude()).orElse(null), people, venue.room(), average, within, home.askFirst(),
                    why);
        }

        private List<Zone> zones(List<Seeker> left) {
            return Zones.of(left, limits.least(), GAP).stream().map(zone -> {
                final Spot middle = Zones.middle(zone);
                final int close = (int) Stream.concat(homes.others().stream(),
                                homes.fit().stream().map(HomePlanning.Home::hostId)).map(spots::get)
                        .filter(each -> each != null && each.to(middle) <= limits.reach()).count();
                return new Zone(places.nameAt(middle.latitude(), middle.longitude()).orElse(null), zone.size(),
                        Math.ceilDiv(zone.size(), limits.ideal()), close);
            }).toList();
        }
    }

    private static int round(double meters) {
        return (int) Math.max(ROUND, Math.round(meters / ROUND) * ROUND);
    }

    /** The exact distance of the one who lives farthest would tell too much. */
    private static int within(double meters) {
        return IntStream.of(STEPS).filter(each -> meters <= each).findFirst().orElse(STEPS[STEPS.length - 1]);
    }

    private static String minutes(int meters) {
        return "unos " + Math.max(5, Math.round(meters / METERS_A_MINUTE / 5) * 5) + " minutos";
    }

    /** Nobody is asked if they have a car. Neither number is told when it, or what is left, is small. */
    private static String onFoot(int people, int far) {
        if (far == 0) {
            return "Todos podrían llegar a pie en 20 minutos o menos.";
        }
        final int close = people - far;
        final boolean told = far >= Headcount.SHOWN_FROM && (close == 0 || close >= Headcount.SHOWN_FROM);
        return (told ? far + " personas quedan" : "Hay personas que quedan")
                + " a más de 20 minutos a pie: pregunta si necesitan transporte.";
    }

    private static String distance(int meters) {
        if (meters < 1000) {
            return meters + " metros";
        }
        final int tenths = Math.round(meters / 100F);
        return (tenths % 10 == 0 ? String.valueOf(tenths / 10) : tenths / 10 + "," + tenths % 10) + " km";
    }

    public enum Goal {
        /** One group, where it helps most. */
        NEW_GROUP,
        /** A place for as many as possible. */
        SPREAD,
        /** Where nobody offers a home that works. */
        GAPS
    }

    /**
     * @param decides   the reader is a pastor
     * @param waiting   people who wait for a group
     * @param unplaced  those whose neighbourhood is not known, so they are in no option
     * @param offered   approved homes that are not paused
     * @param fit       those that may be used on that day
     * @param others    days when more homes would work, at the same hour
     * @param scattered people left out who live far from each other
     */
    public record Result(boolean decides, Headcount waiting, Headcount unplaced, int offered, int fit,
                         List<HomePlanning.Fit> others, List<Option> options, List<Zone> zones, Headcount scattered) {
    }

    /** @param average in meters */
    public record Option(String title, Headcount seated, Headcount pending, int average, List<Chosen> homes,
                         List<Joined> groups) {
    }

    /**
     * A home where a group could begin.
     *
     * @param people never fewer than five
     * @param within nobody lives farther than this, in meters
     * @param why    fixed phrases: no machine writes them
     */
    public record Chosen(UUID offerId, String host, String area, int people, int room, int average, int within,
                         boolean askFirst, List<String> why) {
    }

    /** A group that already goes on, with places for some of them. */
    public record Joined(UUID id, String name, Headcount people) {
    }

    /**
     * Where a home is missing.
     *
     * @param area  told as a neighbourhood, never as a point; {@code null} outside the city
     * @param homes how many are needed
     * @param close homes offered nearby that do not work for that day, or have no place left
     */
    public record Zone(String area, int people, int homes, int close) {
    }
}
