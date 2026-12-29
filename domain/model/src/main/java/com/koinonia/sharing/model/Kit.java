package com.koinonia.sharing.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * What one family receives, such as a grocery bag. It never has medicines.
 *
 * @param families how many the church wants to reach
 */
public record Kit(UUID id, String name, int families, List<Part> parts, int version) {
    private static final int MAX_FAMILIES = 1000;
    private static final int MAX_PARTS = 30;
    private static final Comparator<Lot> SOONEST = Comparator
            .comparing(Lot::expiresOn, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(Lot::id);

    public static Kit create(String name, int families, List<Part> parts) {
        return checked(UUID.randomUUID(), name, families, parts, 1);
    }

    public Kit change(String newName, int newFamilies, List<Part> newParts) {
        return checked(id, newName, newFamilies, newParts, version + 1);
    }

    private static Kit checked(UUID id, String name, int families, List<Part> parts, int version) {
        requireFamilies(families);
        if (parts == null || parts.isEmpty() || parts.size() > MAX_PARTS) {
            throw SharingException.invalid("Agrega entre 1 y " + MAX_PARTS + " cosas.");
        }
        for (int each = 0; each < parts.size(); each++) {
            final Supply supply = parts.get(each).supply();
            if (parts.subList(0, each).stream().anyMatch(other -> other.supply().isSame(supply))) {
                throw SharingException.invalid("«" + supply.name() + "» está dos veces. Déjalo una sola vez.");
            }
        }
        return new Kit(id, Words.title(name, "Nombre"), families, List.copyOf(parts), version);
    }

    private static void requireFamilies(int families) {
        if (families < 1 || families > MAX_FAMILIES) {
            throw SharingException.invalid("Familias: escribe un número entre 1 y " + MAX_FAMILIES + ".");
        }
    }

    /** What there is today for this kit alone: another one may need the same things. */
    public Stock stock(List<Lot> lots, LocalDate today) {
        final List<Have> all = parts.stream().map(part -> new Have(part,
                good(part, lots, today).stream().mapToInt(Lot::quantity).sum(), families)).toList();
        return new Stock(all.stream().mapToInt(each -> each.quantity() / each.part().quantity()).min().orElse(0), all);
    }

    /** How much of each lot, taking first what expires first. */
    public List<Taken> pick(List<Lot> lots, int wanted, LocalDate today) {
        requireFamilies(wanted);
        final int complete = stock(lots, today).complete();
        if (wanted > complete) {
            throw SharingException.notReady(complete == 0 ? "Hoy no alcanza para ninguno completo."
                    : "Hoy solo alcanza para " + complete + ". Escribe un número menor.");
        }
        final List<Taken> taken = new ArrayList<>();
        for (final Part part : parts) {
            int left = part.quantity() * wanted;
            for (final Lot lot : good(part, lots, today)) {
                final int some = Math.min(left, lot.quantity());
                if (some > 0) {
                    taken.add(new Taken(lot.id(), some));
                    left -= some;
                }
            }
        }
        return taken;
    }

    private static List<Lot> good(Part part, List<Lot> lots, LocalDate today) {
        return lots.stream().filter(each -> each.supply().isSame(part.supply()) && !each.isExpired(today))
                .sorted(SOONEST).toList();
    }

    /** @param quantity for one family */
    public record Part(Supply supply, int quantity) {
        private static final int MOST = 100;

        public static Part of(Supply supply, int quantity) {
            if (supply.isMedicine()) {
                throw SharingException.invalid("Las medicinas no van aquí: las entrega el área de la salud.");
            }
            if (quantity < 1 || quantity > MOST) {
                throw SharingException.invalid("Cantidad por familia: escribe un número entre 1 y " + MOST + ".");
            }
            return new Part(supply, quantity);
        }
    }

    /** @param quantity what there is and has not expired */
    public record Have(Part part, int quantity, int families) {
        /** To reach every family. */
        public int missing() {
            return Math.max(0, part.quantity() * families - quantity);
        }
    }

    /** @param complete how many families can receive everything */
    public record Stock(int complete, List<Have> parts) {
    }

    public record Taken(UUID lotId, int quantity) {
    }
}
