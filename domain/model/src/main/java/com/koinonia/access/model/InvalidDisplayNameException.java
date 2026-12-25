package com.koinonia.access.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public class InvalidDisplayNameException extends DomainException {
    public static final String CODE = "INVALID_DISPLAY_NAME";

    public InvalidDisplayNameException() {
        super(CODE, ErrorKind.INVALID,
                "Escribe un nombre de entre 1 y " + Account.DISPLAY_NAME_MAX + " caracteres.");
    }
}
