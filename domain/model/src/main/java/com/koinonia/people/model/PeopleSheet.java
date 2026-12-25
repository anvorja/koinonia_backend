package com.koinonia.people.model;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** The content of a file of people, before knowing if it makes sense. */
public record PeopleSheet(List<String> headers, List<SheetRow> rows) {
    public static final int MAX_ROWS = 500;

    /** Fails when no row could be used; a problem in one row is not a problem of the file. */
    public List<ImportRow> understand(LocalDate today) {
        final Set<ImportColumn> present = EnumSet.noneOf(ImportColumn.class);
        for (final String header : headers) {
            ImportColumn.of(header).filter(column -> !present.add(column)).ifPresent(repeated -> {
                throw PeopleException.invalid("La columna " + repeated.header() + " está repetida.");
            });
        }
        final String missing = Arrays.stream(ImportColumn.values())
                .filter(column -> column.isRequired() && !present.contains(column)).map(ImportColumn::header)
                .collect(Collectors.joining(", "));
        if (!missing.isEmpty()) {
            throw PeopleException.invalid("Faltan columnas en la primera fila: " + missing + ".");
        }
        if (rows.isEmpty()) {
            throw PeopleException.invalid("El archivo no tiene personas.");
        }
        if (rows.size() > MAX_ROWS) {
            throw PeopleException.invalid("Divide el archivo: máximo " + MAX_ROWS + " personas cada vez.");
        }
        return rows.stream().map(row -> ImportRow.read(row, today)).toList();
    }

    public List<String> ignoredHeaders() {
        return headers.stream().filter(header -> ImportColumn.of(header).isEmpty()).toList();
    }
}
