package com.koinonia.territory.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The official map of Cali. The same place always falls in the same area. */
public final class CityMap {
    /** Changes with the file, whose origin and licence are in FUENTE.md. */
    public static final String VERSION = "2026-0636";
    public static final String SOURCE = "Alcaldía de Santiago de Cali, IDESC. Acuerdo 0636 de 2026.";

    private static final String FILE = "/territory/areas.txt";
    private static final int FIELDS = 6;
    private static final Set<String> TOWNS_NEARBY = Set.of("jamundi", "yumbo", "palmira", "candelaria");

    private final Map<String, Area> areas;
    private final Map<String, Shape> shapes;
    private final Map<String, String> byName;

    private CityMap(Map<String, Area> areas, Map<String, Shape> shapes) {
        this.areas = areas;
        this.shapes = shapes;
        this.byName = new HashMap<>();
        // The first kind of name that is of only one area wins: what people write is not always the official name.
        for (final Function<Area, String> name : List.<Function<Area, String>>of(each -> plain(each.label()),
                each -> plain(each.name()), each -> brief(each.name()))) {
            areas.values().stream().collect(Collectors.groupingBy(name)).forEach((written, found) -> {
                if (found.size() == 1) {
                    byName.putIfAbsent(written, found.getFirst().code());
                }
            });
        }
    }

    public static CityMap load() {
        try (InputStream file = CityMap.class.getResourceAsStream(FILE);
                BufferedReader lines = new BufferedReader(new InputStreamReader(file, StandardCharsets.UTF_8))) {
            return read(lines.lines().toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static CityMap read(List<String> lines) {
        final List<Area> read = new ArrayList<>();
        final Map<String, Shape> shapes = new HashMap<>();
        for (final String line : lines) {
            final String[] fields = line.split("\t", FIELDS);
            read.add(new Area(fields[0], fields[1], fields[1], Area.Kind.valueOf(fields[2]),
                    fields[3].isEmpty() ? null : fields[3], Set.of(fields[4].split(","))));
            shapes.put(fields[0], Shape.read(fields[5]));
        }
        final Map<String, Long> names = read.stream()
                .collect(Collectors.groupingBy(Area::name, Collectors.counting()));
        return new CityMap(read.stream().map(each -> each.labelled(names.get(each.name()) > 1))
                .collect(Collectors.toMap(Area::code, Function.identity(), (one, same) -> one, TreeMap::new)), shapes);
    }

    /** In alphabetical order. */
    public List<Area> areas() {
        return areas.values().stream()
                .sorted(Comparator.comparing(Area::label, Collator.getInstance(Locale.of("es")))).toList();
    }

    public Optional<Area> find(String code) {
        return Optional.ofNullable(areas.get(code));
    }

    /** Empty outside the city. On a border, always the one with the first code. */
    public Optional<Area> at(double latitude, double longitude) {
        return areas.values().stream().filter(each -> shapes.get(each.code()).covers(latitude, longitude)).findFirst();
    }

    /** Latitude and longitude of the middle of an area, for who did not mark their home. */
    public double[] middle(Area area) {
        return shapes.get(area.code()).middle();
    }

    /** What someone wrote. Empty when it is not known, or when two areas could be the one. */
    public Optional<Area> named(String written) {
        return written == null ? Optional.empty() : Stream.of(plain(written), brief(written)).map(byName::get)
                .filter(code -> code != null).findFirst().map(areas::get);
    }

    /** The name of another town of the region, from where people also come. */
    public static boolean isOutside(String written) {
        return written != null && Stream.of(plain(written).split(" ")).anyMatch(TOWNS_NEARBY::contains);
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ").strip();
    }

    private static String brief(String text) {
        return plain(text).replaceFirst("^(barrio|urbanizacion|sector|corregimiento( de)?) ", "");
    }

    /** One closed line, without holes. */
    private record Shape(double[] longitudes, double[] latitudes) {
        static Shape read(String written) {
            final String[] points = written.split(" ");
            final double[] longitudes = new double[points.length];
            final double[] latitudes = new double[points.length];
            for (int i = 0; i < points.length; i++) {
                final int comma = points[i].indexOf(',');
                longitudes[i] = Double.parseDouble(points[i].substring(0, comma));
                latitudes[i] = Double.parseDouble(points[i].substring(comma + 1));
            }
            return new Shape(longitudes, latitudes);
        }

        double[] middle() {
            return new double[] {(Arrays.stream(latitudes).min().orElseThrow()
                    + Arrays.stream(latitudes).max().orElseThrow()) / 2, (Arrays.stream(longitudes).min().orElseThrow()
                    + Arrays.stream(longitudes).max().orElseThrow()) / 2};
        }

        /** A line that leaves from inside crosses the border an odd number of times. */
        boolean covers(double latitude, double longitude) {
            boolean inside = false;
            for (int i = 0, last = latitudes.length - 1; i < latitudes.length; last = i++) {
                if (latitudes[i] > latitude != latitudes[last] > latitude && longitude
                        < (longitudes[last] - longitudes[i]) * (latitude - latitudes[i])
                        / (latitudes[last] - latitudes[i]) + longitudes[i]) {
                    inside = !inside;
                }
            }
            return inside;
        }
    }
}
