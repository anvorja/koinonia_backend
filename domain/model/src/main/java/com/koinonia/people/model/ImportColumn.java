package com.koinonia.people.model;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** What a file may bring. Passwords, roles, permissions and visibility are not here on purpose. */
public enum ImportColumn {
    ID_ORIGEN(true),
    NOMBRES(true),
    APELLIDOS(true),
    ESTADO_MEMBRESIA(true),
    FECHA_NACIMIENTO(false),
    CORREO(false),
    SECTOR(false, "barrio"),
    OCUPACION(false, "profesion"),
    SEDE(false),
    DIRECCION(false, "domicilio"),
    INICIO_CONGREGACION(false),
    INICIO_MEMBRESIA(false),
    BAUTISMO_CONFIRMADO(false, "bautismo");

    private final boolean required;
    private final List<String> otherNames;

    ImportColumn(boolean required, String... otherNames) {
        this.required = required;
        this.otherNames = List.of(otherNames);
    }

    public boolean isRequired() {
        return required;
    }

    /** The header that the template uses. */
    public String header() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Optional<ImportColumn> of(String header) {
        final String clean = Names.fold(header).replaceAll("[^a-z0-9]+", "_");
        for (final ImportColumn column : values()) {
            if (column.header().equals(clean) || column.otherNames.contains(clean)) {
                return Optional.of(column);
            }
        }
        return Optional.empty();
    }
}
