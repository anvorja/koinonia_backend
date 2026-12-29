package com.koinonia.territory.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class TerritoryException extends DomainException {

    private TerritoryException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static TerritoryException sectorNotFound() {
        return new TerritoryException("NOT_FOUND", ErrorKind.NOT_FOUND, "No encontramos ese sector.");
    }

    public static TerritoryException unknownArea() {
        return new TerritoryException("UNKNOWN_AREA", ErrorKind.INVALID,
                "Uno de los barrios no está en el mapa. Elígelos de la lista.");
    }
}
