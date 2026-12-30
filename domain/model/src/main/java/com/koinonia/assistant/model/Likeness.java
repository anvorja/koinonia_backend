package com.koinonia.assistant.model;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * How much two texts are about the same. The rarest words count more, and a word that nobody expected takes the texts
 * apart: that is what stops a good question with something else hidden in it.
 */
final class Likeness {
    private final Map<String, Double> weights = new HashMap<>();
    private final double unknown;

    Likeness(List<List<String>> all) {
        final Map<String, Integer> in = new HashMap<>();
        all.forEach(terms -> new HashSet<>(terms).forEach(term -> in.merge(term, 1, Integer::sum)));
        in.forEach((term, times) -> weights.put(term, weight(all.size(), times)));
        this.unknown = weight(all.size(), 0);
    }

    private static double weight(int all, int times) {
        return 1 + Math.log((1.0 + all) / (1.0 + times));
    }

    /** Whether the church has used all those words. */
    boolean knows(List<String> terms) {
        return weights.keySet().containsAll(terms);
    }

    Weighed weigh(List<String> terms) {
        final Map<String, Double> values = new HashMap<>();
        terms.forEach(term -> values.merge(term, 1.0, Double::sum));
        values.replaceAll((term, times) -> (1 + Math.log(times)) * weights.getOrDefault(term, unknown));
        final double size = Math.sqrt(values.values().stream().mapToDouble(each -> each * each).sum());
        return new Weighed(values, size);
    }

    /** How much of what is asked is in a longer text. */
    static double covered(Weighed asked, Weighed text) {
        if (asked.size == 0) {
            return 0;
        }
        final double found = asked.values.entrySet().stream().filter(each -> text.values.containsKey(each.getKey()))
                .mapToDouble(each -> each.getValue() * each.getValue()).sum();
        return Math.sqrt(found) / asked.size;
    }

    record Weighed(Map<String, Double> values, double size) {
        double like(Weighed other) {
            if (size == 0 || other.size == 0) {
                return 0;
            }
            return values.entrySet().stream()
                    .mapToDouble(each -> each.getValue() * other.values.getOrDefault(each.getKey(), 0.0)).sum()
                    / (size * other.size);
        }
    }
}
