package com.koinonia.access.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public class AccountNotActiveException extends DomainException {
    public static final String CODE = "ACCOUNT_NOT_ACTIVE";

    public AccountNotActiveException() {
        super(CODE, ErrorKind.FORBIDDEN, "Tu cuenta no está activa. Comunícate con la iglesia para recibir ayuda.");
    }
}
