package com.koinonia.people.model;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One row of a file, already understood.
 *
 * @param label    name as written, so the person who reviews can find it
 * @param facts    null when there are problems
 * @param problems in words for the person who reviews; empty when the row can be used
 */
public record ImportRow(int number, String sourceCode, String label, RecordFacts facts, List<String> problems) {
    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{1,40}");
    private static final Map<String, Membership> MEMBERSHIPS = Map.of("miembro", Membership.MEMBER,
            "asistente", Membership.RECOGNIZED, "congregante", Membership.RECOGNIZED,
            "nuevo congregante", Membership.NEWCOMER, "inactivo", Membership.INACTIVE);
    private static final Map<String, Baptism> BAPTISMS = Map.of("si", Baptism.CONFIRMED,
            "no", Baptism.NOT_BAPTIZED, "sin verificar", Baptism.UNVERIFIED);
    private static final DateTimeFormatter LOCAL_DATE =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);

    public ImportRow {
        problems = List.copyOf(problems);
    }

    public boolean isUsable() {
        return problems.isEmpty();
    }

    ImportRow rejected(String problem) {
        final List<String> all = new ArrayList<>(problems);
        all.add(problem);
        return new ImportRow(number, sourceCode, label, null, all);
    }

    public static ImportRow read(SheetRow row, LocalDate today) {
        return new Reader(row).read(today);
    }

    private static final class Reader {
        private final int number;
        private final Map<ImportColumn, String> values = new EnumMap<>(ImportColumn.class);
        private final Set<ImportColumn> unreadable = new HashSet<>();
        private final List<String> problems = new ArrayList<>();

        Reader(SheetRow row) {
            this.number = row.number();
            row.cells().forEach((header, value) ->
                    ImportColumn.of(header).ifPresent(column -> values.put(column, value.strip())));
            row.unreadable().forEach(header -> ImportColumn.of(header).ifPresent(unreadable::add));
        }

        ImportRow read(LocalDate today) {
            unreadable.stream().sorted().forEach(column ->
                    problems.add(column.header() + ": escribe el valor, no una fórmula."));
            for (final ImportColumn column : ImportColumn.values()) {
                if (column.isRequired() && text(column) == null && !unreadable.contains(column)) {
                    problems.add(column.header() + ": falta este dato.");
                }
            }
            final String code = text(ImportColumn.ID_ORIGEN);
            if (code != null && !CODE.matcher(code).matches()) {
                problems.add("id_origen: usa solo letras, números y guiones, máximo 40.");
            }
            final String name = String.join(" ", values.getOrDefault(ImportColumn.NOMBRES, ""),
                    values.getOrDefault(ImportColumn.APELLIDOS, "")).strip();
            final RecordFacts facts = new RecordFacts(name, date(ImportColumn.FECHA_NACIMIENTO),
                    option(ImportColumn.ESTADO_MEMBRESIA, MEMBERSHIPS,
                            "Miembro, Asistente, Nuevo congregante o Inactivo"),
                    date(ImportColumn.INICIO_CONGREGACION), date(ImportColumn.INICIO_MEMBRESIA),
                    option(ImportColumn.BAUTISMO_CONFIRMADO, BAPTISMS, "Sí, No o Sin verificar"), null,
                    text(ImportColumn.CORREO), text(ImportColumn.SECTOR), text(ImportColumn.OCUPACION),
                    text(ImportColumn.SEDE), text(ImportColumn.DIRECCION));
            final RecordFacts valid = problems.isEmpty() ? validate(facts, today) : null;
            return new ImportRow(number, cut(code, 40), cut(name, RecordFacts.NAME_MAX), valid, problems);
        }

        private RecordFacts validate(RecordFacts facts, LocalDate today) {
            try {
                return facts.validate(today);
            } catch (PeopleException error) {
                problems.add(error.getMessage());
                return null;
            }
        }

        private String text(ImportColumn column) {
            final String value = values.get(column);
            return value == null || value.isEmpty() ? null : value;
        }

        private LocalDate date(ImportColumn column) {
            final String value = text(column);
            if (value == null) {
                return null;
            }
            try {
                return value.contains("/") ? LocalDate.parse(value, LOCAL_DATE) : LocalDate.parse(value);
            } catch (DateTimeException error) {
                problems.add(column.header() + ": usa una fecha de Excel, AAAA-MM-DD o DD/MM/AAAA.");
                return null;
            }
        }

        private <T> T option(ImportColumn column, Map<String, T> options, String allowed) {
            final String value = text(column);
            if (value == null) {
                return null;
            }
            final T found = options.get(Names.fold(value));
            if (found == null) {
                problems.add(column.header() + ": usa " + allowed + ".");
            }
            return found;
        }

        private static String cut(String value, int max) {
            return value == null || value.length() <= max ? value : value.substring(0, max);
        }
    }
}
