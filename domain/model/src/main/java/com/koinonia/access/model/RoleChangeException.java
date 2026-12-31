package com.koinonia.access.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class RoleChangeException extends DomainException {

    private RoleChangeException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static RoleChangeException notAllowed() {
        return new RoleChangeException("ROLE_CHANGE_NOT_ALLOWED", ErrorKind.FORBIDDEN,
                "No tienes permiso para hacer esto.");
    }

    public static RoleChangeException technicalAccount() {
        return new RoleChangeException("TECHNICAL_ACCOUNT", ErrorKind.FORBIDDEN,
                "Con esta cuenta cuidas la comunidad, pero no participas. Para participar, usa tu cuenta personal.");
    }

    public static RoleChangeException ownRoles() {
        return new RoleChangeException("OWN_ROLES", ErrorKind.FORBIDDEN,
                "No puedes cambiar tus propios roles. Pídeselo a otra persona autorizada.");
    }

    public static RoleChangeException ownVerification() {
        return new RoleChangeException("OWN_VERIFICATION", ErrorKind.FORBIDDEN,
                "No puedes cambiar tu propia verificación. Pídeselo a otra persona autorizada.");
    }

    public static RoleChangeException verificationUnchanged() {
        return new RoleChangeException("VERIFICATION_UNCHANGED", ErrorKind.CONFLICT,
                "La verificación de esta persona ya cambió. Actualiza la página.");
    }

    public static RoleChangeException secondFactorRequired() {
        return new RoleChangeException("SECOND_FACTOR_REQUIRED", ErrorKind.FORBIDDEN,
                "Confirma que eres tú con el segundo paso de ingreso para hacer esto.");
    }

    public static RoleChangeException ownStatus() {
        return new RoleChangeException("OWN_STATUS", ErrorKind.FORBIDDEN,
                "No puedes suspender ni borrar tu propia cuenta.");
    }

    public static RoleChangeException statusUnchanged() {
        return new RoleChangeException("STATUS_UNCHANGED", ErrorKind.CONFLICT,
                "El estado de esta cuenta ya cambió. Actualiza la página.");
    }

    public static RoleChangeException invalidReason() {
        return new RoleChangeException("INVALID_REASON", ErrorKind.INVALID, "Escribe el motivo.");
    }

    public static RoleChangeException invalidEnd() {
        return new RoleChangeException("INVALID_END", ErrorKind.INVALID,
                "Elige hasta qué día: de hoy en adelante y máximo un año.");
    }

    public static RoleChangeException noAuthenticator() {
        return new RoleChangeException("NO_AUTHENTICATOR", ErrorKind.CONFLICT,
                "Esta persona no tiene una app de autenticación. Puede ingresar solo con su contraseña.");
    }

    public static RoleChangeException wrongWord() {
        return new RoleChangeException("WRONG_WORD", ErrorKind.INVALID,
                "Escribe " + StatusChange.OWN_WORD + " para confirmar.");
    }

    public static RoleChangeException superAdminStays() {
        return new RoleChangeException("SUPER_ADMIN_STAYS", ErrorKind.CONFLICT,
                "La cuenta del superadministrador no se borra desde aquí: la iglesia quedaría sin quien cuide el "
                        + "sistema.");
    }

    public static RoleChangeException wrongCode() {
        return new RoleChangeException("WRONG_CODE", ErrorKind.INVALID,
                "Ese no es el código de esta persona. Cópialo de su cuenta.");
    }

    public static RoleChangeException notFound() {
        return new RoleChangeException("NOT_FOUND", ErrorKind.NOT_FOUND,
                "No encontramos lo que buscas. Actualiza la página.");
    }

    public static RoleChangeException cannotHold() {
        return new RoleChangeException("ACCOUNT_CANNOT_HOLD_ROLE", ErrorKind.CONFLICT,
                "Esta persona necesita una cuenta activa y verificada para recibir ese rol.");
    }

    public static RoleChangeException alreadyAssigned() {
        return new RoleChangeException("ROLE_ALREADY_ASSIGNED", ErrorKind.CONFLICT, "Esta persona ya tiene ese rol.");
    }

    public static RoleChangeException needsScope() {
        return new RoleChangeException("ROLE_NEEDS_SCOPE", ErrorKind.INVALID,
                "Elige el grupo, ministerio o sector de ese rol.");
    }

    public static RoleChangeException alreadyExpired() {
        return new RoleChangeException("INVALID_EXPIRY", ErrorKind.INVALID, "Elige una fecha de hoy en adelante.");
    }

    public static RoleChangeException shortSearch() {
        return new RoleChangeException("SEARCH_TOO_SHORT", ErrorKind.INVALID, "Escribe al menos 2 letras.");
    }
}
