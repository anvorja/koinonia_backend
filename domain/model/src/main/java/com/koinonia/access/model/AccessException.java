package com.koinonia.access.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class AccessException extends DomainException {

    private AccessException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static AccessException emailInUse() {
        return new AccessException("EMAIL_IN_USE", ErrorKind.CONFLICT,
                "Ya hay una cuenta con ese correo. Cada persona necesita el suyo.");
    }

    public static AccessException alreadyUsed() {
        return new AccessException("ACCESS_ALREADY_USED", ErrorKind.CONFLICT,
                "Esta persona ya eligió su propia clave. Nadie más puede cambiarla desde aquí.");
    }

    public static AccessException secondFactorReady() {
        return new AccessException("SECOND_FACTOR_READY", ErrorKind.CONFLICT,
                "Ya configuraste tu app de autenticación. Ingresa de nuevo y usa su código.");
    }

    public static AccessException wrongCode() {
        return new AccessException("WRONG_CODE", ErrorKind.INVALID,
                "Ese código no es válido. Escribe los 6 números que muestra tu app ahora.");
    }

    public static AccessException unavailable() {
        return new AccessException("IDENTITY_UNAVAILABLE", ErrorKind.UNAVAILABLE,
                "El servicio de ingreso no respondió. Inténtalo de nuevo en unos minutos.");
    }
}
